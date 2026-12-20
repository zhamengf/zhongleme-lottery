package app.zhongjiangme

import android.app.Application
import app.zhongjiangme.data.DurableStore
import app.zhongjiangme.data.LocalEngine
import kotlin.concurrent.thread

class LotteryApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DurableStore.attach(this)
        thread(name = "engine-boot") {
            DurableStore.restoreIfNeeded(this)
            LocalEngine.start(this)
            DurableStore.sync(this)
        }
    }
}
