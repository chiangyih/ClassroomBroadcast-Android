package tw.edu.hhvs.classroombroadcast.sender.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus
import tw.edu.hhvs.classroombroadcast.sender.protocol.AckDetails
import tw.edu.hhvs.classroombroadcast.sender.protocol.PacketCodec
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

data class TargetDeliveryUpdate(
    val targetKey: String,
    val status: DeliveryStatus? = null,
    val attemptCount: Int? = null,
    val remoteClientId: String? = null,
    val lastAckTime: String? = null,
)

/**
 * Symmetric UDP unicast broadcaster:
 * Keeps a single ephemeral DatagramSocket open for the entire round so classroom receivers
 * can reply back to the exact source port across stateful cross-VLAN firewalls.
 */
object UdpBroadcastService {
    private val ackTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    private data class EndpointKey(val hostAddress: String, val port: Int)

    suspend fun send(
        targets: List<ClassroomTarget>,
        payload: ByteArray,
        messageId: String,
        maxRetries: Int,
        timeoutMs: Int,
        onUpdate: (TargetDeliveryUpdate) -> Unit,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) = withContext(ioDispatcher) {
        if (targets.isEmpty()) return@withContext

        val resolved = targets.associateBy { target ->
            val addr = InetAddress.getByName(target.ipAddress)
            EndpointKey(addr.hostAddress ?: target.ipAddress, target.port)
        }
        val targetAddresses = targets.associateWith { InetAddress.getByName(it.ipAddress) }
        val statuses = ConcurrentHashMap<String, DeliveryStatus>().apply {
            targets.forEach { put(it.key, DeliveryStatus.Sending) }
        }
        val attempts = ConcurrentHashMap<String, Int>()
        val sentAtNanos = ConcurrentHashMap<String, Long>()
        val allConfirmed = CompletableDeferred<Unit>()

        val socket = DatagramSocket(0).apply {
            soTimeout = 100
        }

        try {
            coroutineScope {
                val receiveJob = launch {
                    val buffer = ByteArray(PacketCodec.MAX_BYTES + 1)
                    while (isActive) {
                        val datagram = DatagramPacket(buffer, buffer.size)
                        try {
                            socket.receive(datagram)
                        } catch (_: SocketTimeoutException) {
                            continue
                        } catch (_: SocketException) {
                            if (!isActive || socket.isClosed) break
                            delay(50)
                            continue
                        } catch (_: IOException) {
                            if (!isActive || socket.isClosed) break
                            delay(50)
                            continue
                        }

                        if (datagram.length > PacketCodec.MAX_BYTES) continue
                        val endpoint = EndpointKey(datagram.address.hostAddress ?: continue, datagram.port)
                        val room = resolved[endpoint] ?: continue
                        val ack = PacketCodec.decodeAck(datagram.data, datagram.offset, datagram.length)
                        if (!PacketCodec.isValid(ack) || ack!!.messageId != messageId) continue
                        val startNanos = sentAtNanos[room.key] ?: continue

                        val nextStatus = when {
                            ack.status == "Displayed" -> DeliveryStatus.Displayed
                            ack.errorMessage == AckDetails.QUEUED -> DeliveryStatus.Queued
                            ack.errorMessage == AckDetails.QUEUE_FULL -> DeliveryStatus.QueueFull
                            else -> DeliveryStatus.ReceivedOnly
                        }

                        if (!statuses.replace(room.key, DeliveryStatus.Sending, nextStatus)) continue
                        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
                        val ackTime = "${LocalTime.now().format(ackTimeFormatter)} ($elapsedMs ms)"
                        onUpdate(
                            TargetDeliveryUpdate(
                                targetKey = room.key,
                                status = nextStatus,
                                remoteClientId = ack.clientId,
                                lastAckTime = ackTime,
                            ),
                        )

                        if (statuses.values.none { it == DeliveryStatus.Sending }) {
                            allConfirmed.complete(Unit)
                        }
                    }
                }

                try {
                    for (attempt in 0..maxRetries) {
                        if (!isActive) throw CancellationException()
                        val remaining = targets.filter { statuses[it.key] == DeliveryStatus.Sending }
                        for (room in remaining) {
                            if (!isActive) throw CancellationException()
                            if (statuses[room.key] != DeliveryStatus.Sending) continue

                            sentAtNanos.putIfAbsent(room.key, System.nanoTime())
                            val count = (attempts[room.key] ?: 0) + 1
                            attempts[room.key] = count
                            onUpdate(TargetDeliveryUpdate(targetKey = room.key, attemptCount = count))

                            try {
                                val address = targetAddresses.getValue(room)
                                socket.send(DatagramPacket(payload, payload.size, address, room.port))
                            } catch (_: IOException) {
                                // Individual send errors do not abort remaining targets.
                            }
                            delay(2)
                        }

                        if (statuses.values.none { it == DeliveryStatus.Sending }) break
                        withTimeoutOrNull(timeoutMs.toLong()) {
                            allConfirmed.await()
                        }
                        if (allConfirmed.isCompleted) break
                    }

                    targets.forEach { room ->
                        if (statuses.replace(room.key, DeliveryStatus.Sending, DeliveryStatus.Unconfirmed)) {
                            onUpdate(TargetDeliveryUpdate(targetKey = room.key, status = DeliveryStatus.Unconfirmed))
                        }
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
                } finally {
                    receiveJob.cancel()
                    socket.close()
                }
            }
        } finally {
            if (!socket.isClosed) socket.close()
        }
    }
}
