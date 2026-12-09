package ink.ptms.adyeshach.impl.util

import com.github.benmanes.caffeine.cache.Caffeine
import ink.ptms.adyeshach.core.Adyeshach
import ink.ptms.adyeshach.core.MinecraftWorldAccess
import ink.ptms.adyeshach.core.util.ifloor
import ink.ptms.adyeshach.minecraft.ChunkPos
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.event.world.ChunkUnloadEvent
import org.bukkit.event.world.WorldUnloadEvent
import taboolib.common.platform.event.SubscribeEvent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Adyeshach
 * ink.ptms.adyeshach.impl.util.ChunkAccess
 *
 * @author 坏黑
 * @since 2022/6/28 14:29
 */
class ChunkAccess(val world: World) {

    val loadingCache = Caffeine.newBuilder()
        .expireAfterWrite(10, TimeUnit.SECONDS)
        .build<Long, Boolean> { world.isChunkLoaded(ChunkPos.getX(it), ChunkPos.getZ(it)) }

    val blockAccessCache = Caffeine.newBuilder()
        .maximumSize(1024)
        .expireAfterAccess(10, TimeUnit.MINUTES)
        .build<Long, MinecraftWorldAccess.BlockAccess>()

    fun isChunkLoaded(chunkX: Int, chunkZ: Int): Boolean {
        return loadingCache.get(ChunkPos.asLong(chunkX, chunkZ))!!
    }

    fun getBlockAccess(chunkX: Int, chunkZ: Int): MinecraftWorldAccess.BlockAccess {
        return blockAccessCache.get(ChunkPos.asLong(chunkX, chunkZ)) {
            Adyeshach.api().getMinecraftAPI().getWorldAccess().createBlockAccess(world, chunkX, chunkZ)
        }!!
    }

    fun getBlockAccessByPos(x: Double, z: Double): MinecraftWorldAccess.BlockAccess {
        return getBlockAccess(floor(x).toInt() shr 4, floor(z).roundToInt() shr 4)
    }

    fun getBlockTypeAndHeight(x: Double, y: Double, z: Double): Pair<Material, Double> {
        return getBlockAccessByPos(x, z).getBlockTypeAndHeight(ifloor(x), ifloor(y), ifloor(z))
    }

    fun getBlockHighest(x: Double, y: Double, z: Double): Double {
        return getBlockAccessByPos(x, z).getHighestBlock(ifloor(x), ifloor(y), ifloor(z))
    }

    companion object {

        private val chunkAccess: MutableMap<String, ChunkAccess> = ConcurrentHashMap()

        fun getChunkAccess(world: World): ChunkAccess {
            val existing = chunkAccess[world.name]
            if (existing != null && existing.world === world) {
                return existing
            }
            // 避免异步线程持已卸载 World 反向写回缓存
            if (Bukkit.getWorld(world.uid) !== world) {
                return ChunkAccess(world)
            }
            val access = ChunkAccess(world)
            chunkAccess[world.name] = access
            return access
        }

        @SubscribeEvent
        private fun onChunkUnload(e: ChunkUnloadEvent) {
            val access = chunkAccess[e.world.name]
            if (access != null && access.world === e.world) {
                val key = ChunkPos.asLong(e.chunk.x, e.chunk.z)
                access.blockAccessCache.invalidate(key)
                access.loadingCache.invalidate(key)
            }
        }

        @SubscribeEvent
        private fun onUnload(e: WorldUnloadEvent) {
            val removed = chunkAccess.remove(e.world.name)
            if (removed != null) {
                removed.blockAccessCache.invalidateAll()
                removed.loadingCache.invalidateAll()
            }
        }
    }
}