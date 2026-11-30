package tw.edu.hhvs.classroombroadcast.sender.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus
import tw.edu.hhvs.classroombroadcast.sender.protocol.AckDetails
import tw.edu.hhvs.classroombroadcast.sender.protocol.AckPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.BroadcastPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.PacketCodec
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class UdpBroadcastServiceTest {
    @Test
    fun handlesDisplayedQueuedAndSelectiveRetriesOverSymmetricSocket() = runBlocking {
        val displayedRecvCount = AtomicInteger(0)
        val displayedSocket = DatagramSocket(0, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 100 }
        val queuedSocket = DatagramSocket(0, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 100 }
        val silentSocket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))

        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverA = Thread {
            val buf = ByteArray(2048)
            while (running.get()) {
                val dp = DatagramPacket(buf, buf.size)
                try {
                    displayedSocket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Exception) {
                    break
                }
                displayedRecvCount.incrementAndGet()
                val req = PacketCodec.decodeBroadcast(dp.data, dp.offset, dp.length) ?: continue
                val ack = PacketCodec.encodeAck(
                    AckPacket(req.messageId, "PC-A", "Displayed", null, 1764500001L),
                )
                displayedSocket.send(DatagramPacket(ack, ack.size, dp.address, dp.port))
            }
        }.apply { start() }

        val serverB = Thread {
            val buf = ByteArray(2048)
            while (running.get()) {
                val dp = DatagramPacket(buf, buf.size)
                try {
                    queuedSocket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Exception) {
                    break
                }
                val req = PacketCodec.decodeBroadcast(dp.data, dp.offset, dp.length) ?: continue
                val ack = PacketCodec.encodeAck(
                    AckPacket(req.messageId, "PC-B", "Received", AckDetails.QUEUED, 1764500001L),
                )
                queuedSocket.send(DatagramPacket(ack, ack.size, dp.address, dp.port))
            }
        }.apply { start() }

        try {
            val targets = listOf(
                ClassroomTarget("R1", "教室1", "127.0.0.1", displayedSocket.localPort),
                ClassroomTarget("R2", "教室2", "127.0.0.1", queuedSocket.localPort),
                ClassroomTarget("R3", "教室3", "127.0.0.1", silentSocket.localPort),
            )
            val packet = BroadcastPacket("20261130-150000-abcdef01", "測試通知", 15, 1764500000L)
            val bytes = PacketCodec.encodeBroadcast(packet)
            val finalStatus = ConcurrentHashMap<String, DeliveryStatus>()
            val attempts = ConcurrentHashMap<String, Int>()

            UdpBroadcastService.send(
                targets = targets,
                payload = bytes,
                messageId = packet.messageId,
                maxRetries = 1,
                timeoutMs = 200,
                onUpdate = { u ->
                    u.status?.let { finalStatus[u.targetKey] = it }
                    u.attemptCount?.let { attempts[u.targetKey] = it }
                },
            )

            assertEquals(DeliveryStatus.Displayed, finalStatus["R1"])
            assertEquals(DeliveryStatus.Queued, finalStatus["R2"])
            assertEquals(DeliveryStatus.Unconfirmed, finalStatus["R3"])
            assertEquals(1, displayedRecvCount.get())
            assertEquals(1, attempts["R1"])
            assertEquals(2, attempts["R3"])
        } finally {
            running.set(false)
            displayedSocket.close()
            queuedSocket.close()
            silentSocket.close()
            serverA.join(500)
            serverB.join(500)
        }
    }

    @Test
    fun cancellationMarksRemainingTargetsCancelled() = runBlocking {
        val silentSocket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        try {
            val targets = listOf(ClassroomTarget("R1", "教室1", "127.0.0.1", silentSocket.localPort))
            val packet = BroadcastPacket("20261130-150000-abcdef02", "取消測試", 15, 1764500000L)
            val finalStatus = ConcurrentHashMap<String, DeliveryStatus>()

            val job = launch {
                try {
                    UdpBroadcastService.send(
                        targets = targets,
                        payload = PacketCodec.encodeBroadcast(packet),
                        messageId = packet.messageId,
                        maxRetries = 5,
                        timeoutMs = 2000,
                        onUpdate = { u -> u.status?.let { finalStatus[u.targetKey] = it } },
                    )
                } catch (_: CancellationException) {
                    // Expected
                }
            }
            delay(80)
            job.cancel()
            job.join()

            assertTrue(finalStatus["R1"] == DeliveryStatus.Cancelled)
        } finally {
            silentSocket.close()
        }
    }
}
