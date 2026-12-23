package app.sakinalauncher.data

import java.util.UUID

/**
 * Reads and writes [AppGroup]s and keeps the Home slots that point at them in step.
 *
 * Groups live in the main [Prefs] file, so config export and import carry them together
 * with the Home slots that reference them.
 */
class AppGroupStore(private val prefs: Prefs) {

    fun getGroups(): List<AppGroup> = AppGroupCodec.decode(prefs.appGroupsJson)

    fun getGroup(id: String): AppGroup? = getGroups().firstOrNull { it.id == id }

    fun create(name: String, members: List<AppGroupMember>): AppGroup {
        val group = AppGroup(UUID.randomUUID().toString(), name.trim(), members.distinct())
        save(getGroups() + group)
        return group
    }

    /** Also renames Home slots that still show the old name; a custom slot name is kept. */
    fun rename(id: String, name: String) {
        val group = getGroup(id) ?: return
        val newName = name.trim()
        update(id) { it.copy(name = newName) }
        slotsShowing(group).forEach { location ->
            if (prefs.getAppName(location) == group.name) prefs.setAppName(location, newName)
        }
    }

    fun setMembers(id: String, members: List<AppGroupMember>) =
        update(id) { it.copy(members = members.distinct()) }

    /** Also empties the Home slots that showed the group. The apps themselves are untouched. */
    fun delete(id: String) {
        val group = getGroup(id) ?: return
        save(getGroups().filterNot { it.id == id })
        slotsShowing(group).forEach { prefs.setHomeSlot(it, name = "", packageName = "") }
    }

    private fun slotsShowing(group: AppGroup): List<Int> =
        Constants.HOME_SLOTS.filter { prefs.getAppPackage(it) == group.slotReference }

    private fun update(id: String, change: (AppGroup) -> AppGroup) =
        save(getGroups().map { if (it.id == id) change(it) else it })

    private fun save(groups: List<AppGroup>) {
        prefs.appGroupsJson = AppGroupCodec.encode(groups)
    }
}
