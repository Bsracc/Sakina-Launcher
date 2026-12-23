package app.sakinalauncher.helper

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import app.sakinalauncher.data.AppGroup
import app.sakinalauncher.data.AppGroupMember
import app.sakinalauncher.data.AppModel
import app.sakinalauncher.data.Prefs
import java.text.Collator

fun AppModel.App.toGroupMember() = AppGroupMember(appPackage, activityClassName, user.toString())

/** The label, marked by the system ("Work Chrome") when the app is in another profile. */
fun AppModel.App.labelWithProfile(context: Context): String =
    if (user == Process.myUserHandle()) appLabel
    else context.packageManager.getUserBadgedLabel(appLabel, user).toString()

/**
 * The group's apps that can be opened right now, sorted by label. Members that are
 * uninstalled, or whose profile is unavailable, are left out but stay in the group.
 *
 * One binder call per member: call it off the main thread.
 */
fun resolveGroupApps(context: Context, prefs: Prefs, group: AppGroup): List<AppModel.App> {
    if (group.members.isEmpty()) return emptyList()
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    val profiles = userManager.userProfiles.associateBy { it.toString() }
    val collator = Collator.getInstance()

    return group.members.mapNotNull { member ->
        // Not getUserHandleFromString(): that falls back to the current user, which would
        // open the personal copy of an app the user grouped from a removed work profile.
        val user = profiles[member.user] ?: return@mapNotNull null
        val activities = runCatching { launcherApps.getActivityList(member.packageName, user) }
            .getOrDefault(emptyList())
        val activity = activities.firstOrNull { it.componentName.className == member.activityClassName }
            ?: activities.firstOrNull()
            ?: return@mapNotNull null
        val label = prefs.getAppRenameLabel(member.packageName).ifBlank { activity.label.toString() }
        AppModel.App(
            appLabel = label,
            key = collator.getCollationKey(label),
            appPackage = member.packageName,
            activityClassName = activity.componentName.className,
            user = user,
        )
    }.sorted()
}
