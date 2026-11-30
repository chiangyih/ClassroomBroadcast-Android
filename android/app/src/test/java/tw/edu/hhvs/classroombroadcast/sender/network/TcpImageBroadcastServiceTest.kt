package tw.edu.hhvs.classroombroadcast.sender.network

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus
import tw.edu.hhvs.classroombroadcast.sender.protocol.AckPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.BroadcastPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.ImageWire
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class TcpImageBroadcastServiceTest {
    @Test
    fun sendsImageFrameAndMapsAckStatusesAndRetriesBehindFirstAttempts() = runBlocking {
        val sampleImage = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 42, 43)
        val receivedOrder = CopyOnWriteArrayList<String>()

        // Server 1 fails first attempt by closing immediately, succeeds on second attempt.
        val server1Attempts = AtomicInteger(0)
        val server1 = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val t1 = Thread {
            repeat(2) {
                val client = try {
                    server1.accept()
                } catch (_: Exception) {
                    return@Thread
                }
                client.use { s ->
                    val n = server1Attempts.incrementAndGet()
                    receivedOrder.add("R1#$n")
                    val msg = ImageWire.readMessage(s.getInputStream())
                    assertArrayEquals(sampleImage, msg.image)
                    if (n == 2) {
                        ImageWire.writeAck(
                            s.getOutputStream(),
                            AckPacket(msg.packet.messageId, "PC-1", "Displayed", null, 1764500001L),
                        )
                    }
                }
            }
        }.apply { start() }

        // Server 2 returns INVALID_IMAGE -> ImageRejected.
        val server2 = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val t2 = Thread {
            val client = try {
                server2.accept()
            } catch (_: Exception) {
                return@Thread
            }
            client.use { s ->
                receivedOrder.add("R2#1")
                val msg = ImageWire.readMessage(s.getInputStream())
                ImageWire.writeAck(
                    s.getOutputStream(),
                    AckPacket(msg.packet.messageId, "PC-2", "Received", ImageWire.INVALID_IMAGE, 1764500001L),
                )
            }
        }.apply { start() }

        try {
            val targets = listOf(
                ClassroomTarget("R1", "教室1", "127.0.0.1", server1.localPort),
                ClassroomTarget("R2", "教室2", "127.0.0.1", server2.localPort),
            )
            val packet = BroadcastPacket("20261130-150000-11223344", "附圖廣播", 15, 1764500000L)
            val finalStatus = ConcurrentHashMap<String, DeliveryStatus>()
            val attempts = ConcurrentHashMap<String, Int>()

            TcpImageBroadcastService.send(
                targets = targets,
                packet = packet,
                image = sampleImage,
                maxRetries = 1,
                timeoutMs = 1500,
                onUpdate = { u ->
                    u.status?.let { finalStatus[u.targetKey] = it }
                    u.attemptCount?.let { attempts[u.targetKey] = it }
                },
                portSelector = { it.port },
            )

            assertEquals(DeliveryStatus.Displayed, finalStatus["R1"])
            assertEquals(2, attempts["R1"])
            assertEquals(DeliveryStatus.ImageRejected, finalStatus["R2"])
            assertEquals(1, attempts["R2"])
        } finally {
            server1.close()
            server2.close()
            t1.join(500)
            t2.join(500)
        }
    }
}
