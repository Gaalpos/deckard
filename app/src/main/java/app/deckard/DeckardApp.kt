package app.deckard

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process

/** Runs before anything else in each of Deckard's processes: the language, which every text needs, and the crash reports. */
class DeckardApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Lang.load(base)
    }

    override fun onCreate() {
        super.onCreate()
        app.deckard.data.Crashes.watch(this)
    }
}

/**
 * Starts Deckard over in a new process. It runs in one of its own: it ends the old one, opens
 * Deckard again and goes.
 */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pid = intent.getIntExtra(EXTRA_PID, 0)
        if (pid > 0 && pid != Process.myPid()) Process.killProcess(pid)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
        Runtime.getRuntime().exit(0)
    }

    companion object { const val EXTRA_PID = "pid" }
}
