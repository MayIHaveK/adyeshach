package ink.ptms.adyeshach.impl.nms

import ink.ptms.adyeshach.core.Adyeshach
import ink.ptms.adyeshach.core.MinecraftMeta
import ink.ptms.adyeshach.core.MinecraftPacketHandler
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import taboolib.common.util.unsafeLazy
import taboolib.module.nms.PacketSender
import taboolib.module.nms.sendBundlePacket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * Adyeshach
 * ink.ptms.adyeshach.impl.nms.DefaultMinecraftPacketHandler
 *
 * @author 坏黑
 * @since 2022/6/28 00:11
 */
class DefaultMinecraftPacketHandler : MinecraftPacketHandler {

    val buffer = ConcurrentHashMap<Player, ConcurrentLinkedQueue<Any>>()
    val metaBuffer = ConcurrentHashMap<Player, ConcurrentLinkedQueue<BufferPacket>>()
    val metadataHandler by unsafeLazy { Adyeshach.api().getMinecraftAPI().getEntityMetadataHandler() }
    private val flushCounter = AtomicInteger(0)
    
    init {
        PacketSender.useMinecraftMethod()
    }

    override fun sendPacket(player: List<Player>, packet: Any) {
        player.forEach {
            if (!it.isOnline) return@forEach
            buffer.getOrPut(it) { ConcurrentLinkedQueue() }.offer(packet)
        }
    }

    override fun bufferMetadataPacket(player: List<Player>, id: Int, packet: MinecraftMeta) {
        player.forEach {
            if (!it.isOnline) return@forEach
            metaBuffer.getOrPut(it) { ConcurrentLinkedQueue() }.offer(BufferPacket(id, packet))
        }
    }

    override fun release(player: Player) {
        buffer.remove(player)
        metaBuffer.remove(player)
    }

    override fun flush(player: List<Player>) {
        player.forEach { p ->
            if (!p.isOnline) {
                buffer.remove(p)
                metaBuffer.remove(p)
                return@forEach
            }
            // 处理普通数据包缓存
            buffer.remove(p)?.also { queue ->
                if (queue.isNotEmpty()) {
                    val packets = queue.toList()
                    packets.chunked(MAX_BATCH_SIZE).forEach { batch ->
                        p.sendBundlePacket(batch)
                    }
                }
            }
            // 处理元数据缓存
            metaBuffer.remove(p)?.also { queue ->
                if (queue.isNotEmpty()) {
                    // 在替换队列前处理当前队列内容
                    val packets = queue.groupBy { it.id }.map { (id, packets) ->
                        metadataHandler.createMetadataPacket(id, packets.map { it.packet })
                    }
                    packets.chunked(MAX_BATCH_SIZE).forEach { batch ->
                        p.sendBundlePacket(batch)
                    }
                }
            }
        }
        if ((flushCounter.incrementAndGet() and 127) == 0) {
            pruneOffline()
        }
    }

    private fun pruneOffline() {
        val onlineCount = Bukkit.getOnlinePlayers().size
        if (buffer.size > onlineCount) {
            buffer.keys.removeIf { !it.isOnline }
        }
        if (metaBuffer.size > onlineCount) {
            metaBuffer.keys.removeIf { !it.isOnline }
        }
    }

    /** 缓存数据包 */
    class BufferPacket(val id: Int, val packet: MinecraftMeta)

    companion object {

        private const val MAX_BATCH_SIZE = 1024
    }
}