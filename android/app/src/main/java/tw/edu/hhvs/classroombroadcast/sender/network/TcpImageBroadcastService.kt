package tw.edu.hhvs.classroombroadcast.sender.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus
import tw.edu.hhvs.classroombroadcast.sender.protocol.AckDetails
import tw.edu.hhvs.classroombroadcast.sender.protocol.AckPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.BroadcastPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.ImageWire
import tw.edu.hhvs.classroombroadcast.sender.protocol.PacketCodec
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Plaintext TCP 55000 image notification broadcaster matching Windows 1.6.1 behavior:
 * Up to 6 concurrent workers pull from a shared FIFO queue; failed retries are re-enqueued
 * behind targets still waiting for their first attempt.
 */
object TcpImageBroadcastService {
    const val MAX_CONCURRENT_TARGETS = 6

    private val ackTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    private data class QueueEntry(
        val room: ClassroomTarget,
        val startedNanos: Long,
        val retriesLeft: Int,
        val attemptCount: Int,
    )

    suspend fun send(
        targets: List<ClassroomTarget>,
        packet: BroadcastPacket,
        image: ByteArray,
        maxRetries: Int,
        timeoutMs: Int,
        onUpdate: (TargetDeliveryUpdate) -> Unit,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        portSelector: (ClassroomTarget) -> Int = { ImageWire.PORT },
    ) = withContext(ioDispatcher) {
        if (targets.isEmpty()) return@withContext

        val queueMutex = Mutex()
        val pending = ArrayDeque<QueueEntry>(targets.size).apply {
            targets.forEach { addLast(QueueEntry(it, startedNanos = 0L, retriesLeft = maxRetries, attemptCount = 0)) }
        }
        val statuses = ConcurrentHashMap<String, DeliveryStatus>().apply {
            targets.forEach { put(it.key, DeliveryStatus.Sending) }
        }

        try {
            coroutineScope {
                val workerCount = minOf(MAX_CONCURRENT_TARGETS, targets.size)
                val jobs = List(workerCount) {
                    launch {
                        while (isActive) {
                            val entry = queueMutex.withLock { pending.removeFirstOrNull() } ?: break
                            val room = entry.room
                            val startedNanos = if (entry.startedNanos == 0L) System.nanoTime() else entry.startedNanos
                            val nextAttempt = entry.attemptCount + 1
                            onUpdate(TargetDeliveryUpdate(targetKey = room.key, attemptCount = nextAttempt))

                            val ack = withTimeoutOrNull(timeoutMs.toLong()) {
                                trySendSingle(
                                    host = room.ipAddress,
                                    port = portSelector(room),
                                    packet = packet,
                                    image = image,
                                    timeoutMs = timeoutMs,
                                )
                            }

                            if (!isActive) throw CancellationException()

                            if (ack == null) {
                                if (entry.retriesLeft > 0) {
                                    queueMutex.withLock {
                                        pending.addLast(
                                            QueueEntry(
                                                room = room,
                                                startedNanos = startedNanos,
                                                retriesLeft = entry.retriesLeft - 1,
                                                attemptCount = nextAttempt,
                                            ),
                                        )
                                    }
                                } else {
                                    statuses[room.key] = DeliveryStatus.Unconfirmed
                                    onUpdate(
                                        TargetDeliveryUpdate(
                                            targetKey = room.key,
                                            status = DeliveryStatus.Unconfirmed,
                                        ),
                                    )
                                }
                            } else {
                                val nextStatus = when {
                                    ack.status == "Displayed" -> DeliveryStatus.Displayed
                                    ack.errorMessage == AckDetails.QUEUED -> DeliveryStatus.Queued
                                    ack.errorMessage == AckDetails.QUEUE_FULL -> DeliveryStatus.QueueFull
                                    ack.errorMessage == ImageWire.DISPLAY_FAILED -> DeliveryStatus.ImageDisplayFailed
                                    else -> DeliveryStatus.ImageRejected
                                }
                                statuses[room.key] = nextStatus
                                val elapsedMs = (System.nanoTime() - startedNanos) / 1_000_000L
                                val ackTime = "${LocalTime.now().format(ackTimeFormatter)} ($elapsedMs ms)"
                                onUpdate(
                                    TargetDeliveryUpdate(
                                        targetKey = room.key,
                                        status = nextStatus,
                                        remoteClientId = ack.clientId,
                                        lastAckTime = ackTime,
                                    ),
                                )
                            }
                        }
                    }
                }
                jobs.joinAll()
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                targets.forEach { room ->
                    if (statuses.replace(room.key, DeliveryStatus.Sending, DeliveryStatus.Cancelled)) {
                        onUpdate(TargetDeliveryUpdate(targetKey = room.key, status = DeliveryStatus.Cancelled))
                    }
                }
            }
            throw e
        }
    }

    private suspend fun trySendSingle(
        host: String,
        port: Int,
        packet: BroadcastPacket,
        image: ByteArray,
        timeoutMs: Int,
    ): AckPacket? = suspendCancellableCoroutine { cont ->
        val socket = Socket()
        cont.invokeOnCancellation {
            try {
                socket.close()
            } catch (_: IOException) {
            }
        }

        val worker = Thread {
            val result = try {
                socket.tcpNoDelay = true
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                ImageWire.writeMessage(socket.getOutputStream(), packet, image)
                val ack = ImageWire.readAck(socket.getInputStream())
                if (ack.messageId == packet.messageId && PacketCodec.isValid(ack)) ack else null
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } finally {
                try {
                    socket.close()
                } catch (_: IOException) {
                }
            }
            if (cont.isActive) {
                cont.resume(result)
            }
        }
        worker.isDaemon = true
        worker.start()
    }
}
