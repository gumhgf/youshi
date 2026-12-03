/**
 * 单独清单小部件的配置页（0.3.5）：标准 AppWidget 配置流程。
 *
 * 添加插件时由桌面拉起，EXTRA_APPWIDGET_ID 指定实例；先置 RESULT_CANCELED
 * （用户中途退出 = 桌面不保留这个实例），选定清单后存配置（appWidgetId 维度）、
 * 立即首刷该实例、置 RESULT_OK 回桌面。选项 = 全部任务 + 每个清单（含收集箱），
 * 数据走 [QingdanWidgetData] 直查，不依赖 Repo。
 */
package com.haooz.chedule.qingdan.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import com.haooz.chedule.R

class QingdanListWidgetConfigureActivity : Activity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    /** 一个选项：listId = null 表示全部任务。 */
    private data class Option(val listId: String?, val name: String, val color: Int, val openCount: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 配置未完成就退出时，桌面应丢弃这个实例。
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContentView(R.layout.widget_qingdan_configure)

        val lists = QingdanWidgetData.lists(this)
        val options = buildList {
            add(
                Option(
                    listId = null,
                    name = "全部任务",
                    color = 0xFF7FA8D9.toInt(),
                    openCount = QingdanWidgetData.openCount(this@QingdanListWidgetConfigureActivity, null),
                )
            )
            lists.forEach { list ->
                add(
                    Option(
                        listId = list.id,
                        name = list.name,
                        color = list.color,
                        openCount = QingdanWidgetData.openCount(
                            this@QingdanListWidgetConfigureActivity, list.id,
                        ),
                    )
                )
            }
        }

        val listView = findViewById<ListView>(R.id.widget_qd_config_list)
        listView.adapter = object : BaseAdapter() {
            override fun getCount(): Int = options.size
            override fun getItem(position: Int): Option = options[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: LayoutInflater.from(parent.context)
                    .inflate(R.layout.widget_qingdan_config_item, parent, false)
                val option = options[position]
                val dot = view.findViewById<View>(R.id.widget_qd_config_dot)
                dot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(option.color or 0xFF000000.toInt())
                }
                view.findViewById<TextView>(R.id.widget_qd_config_name).text = option.name
                view.findViewById<TextView>(R.id.widget_qd_config_count).text =
                    "${option.openCount} 件待办"
                return view
            }
        }
        listView.setOnItemClickListener { _, _, position, _ ->
            val option = options[position]
            QingdanWidgets.saveConfiguredListId(this, appWidgetId, option.listId)
            QingdanListWidgetProvider.updateOne(this, appWidgetId)
            val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, result)
            finish()
        }
    }
}
