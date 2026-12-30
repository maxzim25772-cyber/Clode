package com.multi.rbx

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class Session(var name: String, var pkg: String, var user: Int, var link: String,
    var ramMb: Int, var fps: Int, var rejoin: Boolean, var running: Boolean = false)

object Store {
    @Synchronized fun load(c: Context): MutableList<Session> {
        val a = JSONArray(c.getSharedPreferences("s", 0).getString("list", "[]"))
        return MutableList(a.length()) { i -> a.getJSONObject(i).run {
            Session(getString("name"), getString("pkg"), getInt("user"), getString("link"),
                getInt("ram"), getInt("fps"), getBoolean("rejoin"), getBoolean("running")) } }
    }
    @Synchronized fun save(c: Context, l: List<Session>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("name", it.name).put("pkg", it.pkg).put("user", it.user)
            .put("link", it.link).put("ram", it.ramMb).put("fps", it.fps)
            .put("rejoin", it.rejoin).put("running", it.running)) }
        c.getSharedPreferences("s", 0).edit().putString("list", a.toString()).apply()
    }
}

object Root {
    fun run(cmd: String): String = try {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor(); out
    } catch (e: Exception) { "Error: ${e.message}" }

    fun pid(s: Session): String? = run("ps -A -o USER,PID,NAME").lines()
        .map { it.trim().split(Regex("\\s+")) }
        .firstOrNull { it.size == 3 && it[2] == s.pkg && it[0].startsWith("u${s.user}_") }?.get(1)

    fun ramMb(pid: String): Int = Regex("TOTAL(?: PSS:)?\\s+(\\d+)")
        .find(run("dumpsys meminfo $pid"))?.groupValues?.get(1)?.toInt()?.div(1024) ?: 0

    /** https://www.roblox.com/games/123/... -> roblox://placeId=123 */
    fun deepLink(link: String): String {
        if (link.trim().matches(Regex("\\d+"))) return "roblox://placeId=${link.trim()}"
        val u = Uri.parse(link.trim())
        val id = Regex("/games/(\\d+)").find(u.path ?: "")?.groupValues?.get(1) ?: return link.trim()
        val code = u.getQueryParameter("privateServerLinkCode")
        return "roblox://placeId=$id" + if (code != null) "&linkCode=$code" else ""
    }

    private fun q(s: String) = "'" + s.replace("'", "") + "'"

    fun launch(s: Session): String {
        if (s.fps > 0) run("cmd game set --fps ${s.fps} --user ${s.user} ${s.pkg}")
        return run("am start --user ${s.user} --windowingMode 5 -a android.intent.action.VIEW " +
            "-d ${q(deepLink(s.link))} -p ${s.pkg}")
    }
    fun stop(s: Session) = run("am force-stop --user ${s.user} ${s.pkg}")
}
