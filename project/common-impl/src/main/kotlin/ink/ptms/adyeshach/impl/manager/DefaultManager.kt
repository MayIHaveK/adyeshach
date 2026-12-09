package ink.ptms.adyeshach.impl.manager

import ink.ptms.adyeshach.core.entity.EntityInstance
import ink.ptms.adyeshach.impl.DefaultAdyeshachAPI
import org.bukkit.World
import org.bukkit.entity.Player
import taboolib.platform.util.onlinePlayers
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListSet
import java.util.function.Predicate

/**
 * Adyeshach
 * ink.ptms.adyeshach.impl.manager.DefaultManager
 *
 * @author 坏黑
 * @since 2022/6/28 00:19
 */
open class DefaultManager : BaseManager() {

    val activeEntity = ConcurrentSkipListSet(Comparator.comparing(EntityInstance::uniqueId))
    val activeEntityByUniqueId = ConcurrentHashMap<String, EntityInstance>()

    override fun getPlayers(): List<Player> {
        return onlinePlayers
    }

    override fun add(entity: EntityInstance) {
        activeEntity.add(entity)
        activeEntityByUniqueId[entity.uniqueId] = entity
    }

    override fun remove(entityInstance: EntityInstance) {
        activeEntity.remove(entityInstance)
        activeEntityByUniqueId.remove(entityInstance.uniqueId)
    }

    override fun getEntities(): List<EntityInstance> {
        return ArrayList(activeEntity)
    }

    override fun getEntities(filter: Predicate<EntityInstance>): List<EntityInstance> {
        return activeEntity.filter { filter.test(it) }
    }

    override fun getEntity(match: Predicate<EntityInstance>): EntityInstance? {
        return activeEntity.firstOrNull { match.test(it) }
    }

    override fun getEntityById(id: String): List<EntityInstance> {
        return activeEntity.filter { it.id == id }
    }

    override fun getEntityById(id: String, filter: Predicate<EntityInstance>): List<EntityInstance> {
        return activeEntity.filter { it.id == id && filter.test(it) }
    }

    override fun getEntityByUniqueId(id: String): EntityInstance? {
        return activeEntityByUniqueId[id]
    }

    override fun isPublic(): Boolean {
        return true
    }

    override fun isTemporary(): Boolean {
        return true
    }

    override fun onDisable() {
        activeEntity.forEach { it.despawn() }
    }

    /**
     * 世界卸载时清理驻留在该世界的实体引用（持久化管理器不删盘，仅从内存表摘除并销毁客户端视图）。
     */
    fun unloadWorld(world: World) {
        val matched = activeEntity.filter { it.world === world }
        if (matched.isEmpty()) return
        matched.forEach { entity ->
            if (isTemporary()) {
                entity.remove()
            } else {
                entity.despawn(removeFromManager = false)
                activeEntity.remove(entity)
                activeEntityByUniqueId.remove(entity.uniqueId)
            }
        }
    }

    override fun checkVisible() {
        activeEntity.forEach { it.checkVisible() }
    }

    override fun onTick() {
        // 处理列表
        activeEntity.forEach {
            // 事件处理
            if (DefaultAdyeshachAPI.localEventBus.callTick(it)) {
                it.onTick()
            }
        }
    }
}