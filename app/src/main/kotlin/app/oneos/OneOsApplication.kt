package app.oneos

import android.app.Application
import app.oneos.data.AppGraph
import app.oneos.data.GraphOwner
import app.oneos.icons.batch.WorkBatchScheduler

class OneOsApplication : Application(), GraphOwner {
    override val graph: AppGraph by lazy { AppGraph(this, WorkBatchScheduler(this), BuildConfig.VERSION_NAME) }
}
