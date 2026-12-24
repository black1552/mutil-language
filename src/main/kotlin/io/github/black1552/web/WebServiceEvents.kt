package io.github.black1552.web

import com.intellij.openapi.project.Project
import com.intellij.util.messages.Topic

/** 语言服务启动/停止/切换文件时通知状态栏刷新。 */
fun interface WebServiceListener {
    fun changed()
}

/** Web 语言服务状态变化的轻量消息总线（项目级）。 */
object WebServiceEvents {

    val TOPIC: Topic<WebServiceListener> =
        Topic.create("Multi Language web service status", WebServiceListener::class.java)

    fun fire(project: Project) {
        if (project.isDisposed) return
        runCatching { project.messageBus.syncPublisher(TOPIC).changed() }
    }
}
