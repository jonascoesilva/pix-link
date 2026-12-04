package br.com.chavepixvalor.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class InMemoryPixKeyStorage : PixKeyStorage {
    private val map = ConcurrentHashMap<Long, PixKey>()
    private val nextId = AtomicLong(1)

    override val allIds: List<Long>
        get() = map.keys.toList().sorted()

    override fun get(id: Long): PixKey? = map[id]

    override fun save(pixKey: PixKey): Long {
        val id = if (pixKey.id == 0L) nextId.getAndIncrement() else pixKey.id
        map[id] = pixKey.copy(id = id)
        return id
    }

    override fun delete(id: Long) {
        map.remove(id)
    }
}
