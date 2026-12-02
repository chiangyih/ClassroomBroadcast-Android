package tw.edu.hhvs.classroombroadcast.sender.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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

    @Test
    fun timeoutMarksTargetUnconfirmedAfterRetriesExhausted() = runBlocking {
        val sampleImage = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2)
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val acceptedSockets = CopyOnWriteArrayList<java.net.Socket>()
        val releaseLatch = CountDownLatch(1)
        val serverThread = Thread {
            repeat(2) {
                val client = try {
                    server.accept()
                } catch (_: Exception) {
                    return@Thread
                }
                acceptedSockets.add(client)
                try {
                    ImageWire.readMessage(client.getInputStream())
                } catch (_: Exception) {
                }
            }
            releaseLatch.await(5, TimeUnit.SECONDS)
        }.apply { start() }

        try {
            val targets = listOf(ClassroomTarget("R1", "教室1", "127.0.0.1", server.localPort))
            val packet = BroadcastPacket("20261130-150000-55667788", "逾時測試", 15, 1764500000L)
            val finalStatus = ConcurrentHashMap<String, DeliveryStatus>()
            val attempts = ConcurrentHashMap<String, Int>()

            TcpImageBroadcastService.send(
                targets = targets,
                packet = packet,
                image = sampleImage,
                maxRetries = 1,
                timeoutMs = 150,
                onUpdate = { u ->
                    u.status?.let { finalStatus[u.targetKey] = it }
                    u.attemptCount?.let { attempts[u.targetKey] = it }
                },
                portSelector = { it.port },
            )

            assertEquals(DeliveryStatus.Unconfirmed, finalStatus["R1"])
            assertEquals(2, attempts["R1"])
        } finally {
            releaseLatch.countDown()
            acceptedSockets.forEach { runCatching { it.close() } }
            server.close()
            serverThread.join(500)
        }
    }

    @Test
    fun cancellationClosesSocketPromptlyAndMarksTargetCancelled() = runBlocking {
        val sampleImage = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 9, 8)
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val accepted = CompletableDeferred<Unit>()
        val serverSawClientClose = CompletableDeferred<Unit>()
        val acceptedSockets = CopyOnWriteArrayList<java.net.Socket>()
        val serverThread = Thread {
            val client = try {
                server.accept()
            } catch (_: Exception) {
                return@Thread
            }
            acceptedSockets.add(client)
            try {
                ImageWire.readMessage(client.getInputStream())
                accepted.complete(Unit)
                // Block reading until client socket is closed by coroutine cancellation.
                while (client.getInputStream().read() != -1) {
                    // Drain any trailing bytes.
                }
            } catch (_: Exception) {
                // Socket closed / reset when client cancels.
            } finally {
                serverSawClientClose.complete(Unit)
            }
        }.apply { start() }

        try {
            val targets = listOf(ClassroomTarget("R1", "教室1", "127.0.0.1", server.localPort))
            val packet = BroadcastPacket("20261130-150000-99aabbcc", "取消測試", 15, 1764500000L)
            val finalStatus = ConcurrentHashMap<String, DeliveryStatus>()

            val job = launch {
                try {
                    TcpImageBroadcastService.send(
                        targets = targets,
                        packet = packet,
                        image = sampleImage,
                        maxRetries = 3,
                        timeoutMs = 5000,
                        onUpdate = { u -> u.status?.let { finalStatus[u.targetKey] = it } },
                        portSelector = { it.port },
                    )
                } catch (_: CancellationException) {
                    // Expected
                }
            }

            assertTrue("Server should accept connection before cancellation", withTimeoutOrNull(2_000L) { accepted.await() } != null)
            val cancelStartedNanos = System.nanoTime()
            job.cancel()
            job.join()
            val cancelElapsedMs = (System.nanoTime() - cancelStartedNanos) / 1_000_000L

            assertEquals(DeliveryStatus.Cancelled, finalStatus["R1"])
            assertTrue("Cancellation should abort promptly without waiting for 5s timeout, took ${cancelElapsedMs}ms", cancelElapsedMs < 2000L)
            assertTrue("Server should observe client socket closure promptly", withTimeoutOrNull(2_000L) { serverSawClientClose.await() } != null)
        } finally {
            acceptedSockets.forEach { runCatching { it.close() } }
            server.close()
            serverThread.join(500)
        }
    }
}
