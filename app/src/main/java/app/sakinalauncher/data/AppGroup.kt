package app.sakinalauncher.data

import org.json.JSONArray
import org.json.JSONObject

/** One app inside an [AppGroup]. [user] is `UserHandle.toString()`, as in the Home slots. */
data class AppGroupMember(
    val packageName: String,
    val activityClassName: String?,
    val user: String,
)

/** A named set of apps, shown as one entry in the App Drawer and usable in a Home slot. */
data class AppGroup(
    val id: String,
    val name: String,
    val members: List<AppGroupMember>,
) {
    /** What a Home slot stores in place of a package name to point at this group. */
    val slotReference: String get() = SLOT_PREFIX + id

    companion object {
        // ':' cannot appear in an Android package name, so this never matches a real app.
        private const val SLOT_PREFIX = "group:"

        /** The group id behind a Home slot's package value, or null when it holds an app. */
        fun idFromSlot(slotPackage: String): String? =
            slotPackage.takeIf { it.startsWith(SLOT_PREFIX) }
                ?.removePrefix(SLOT_PREFIX)
                ?.takeIf { it.isNotBlank() }
    }
}

/** Pure JSON codec for the [Prefs.appGroupsJson] value. Skips entries it cannot read. */
object AppGroupCodec {

    fun encode(groups: List<AppGroup>): String {
        val array = JSONArray()
        groups.forEach { group ->
            val members = JSONArray()
            group.members.forEach { member ->
                members.put(
                    JSONObject()
                        .put("package", member.packageName)
                        .put("activity", member.activityClassName.orEmpty())
                        .put("user", member.user)
                )
            }
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("members", members)
            )
        }
        return array.toString()
    }

    fun decode(json: String): List<AppGroup> {
        if (json.isBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val group = array.optJSONObject(index) ?: return@mapNotNull null
            val id = group.optString("id")
            val name = group.optString("name")
            if (id.isBlank() || name.isBlank()) return@mapNotNull null
            AppGroup(id, name, decodeMembers(group.optJSONArray("members")))
        }
    }

    private fun decodeMembers(array: JSONArray?): List<AppGroupMember> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val member = array.optJSONObject(index) ?: return@mapNotNull null
            val packageName = member.optString("package")
            if (packageName.isBlank()) return@mapNotNull null
            AppGroupMember(
                packageName = packageName,
                activityClassName = member.optString("activity").ifBlank { null },
                user = member.optString("user"),
            )
        }
    }
}
