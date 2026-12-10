package com.imbatok.patcher

import android.app.Application
import com.imbatok.patcher.work.News
import com.imbatok.patcher.work.Notify

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val words = Strings.of(this)
        Notify.channels(this, words.workChannel, words.newsChannel)
        News.schedule(this)
    }
}
