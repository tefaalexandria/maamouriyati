package com.maamouriyati.geckotest

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * تجربة صغيرة: GeckoView (محرك فايرفوكس) بيفتح صفحة دخول بوابة الضرائب.
 * الهدف: نعرف إذا كانت الصفحة بترسم على الجهاز اللي الـWebView فشل عليه.
 */
class GeckoActivity : Activity() {

    private lateinit var runtime: GeckoRuntime
    private lateinit var session: GeckoSession
    private lateinit var view: GeckoView
    private lateinit var status: TextView
    private var lastUrl: String = ""

    private val startUrl =
        "https://id.eta.gov.eg/connect/authorize?client_id=9A029E3B-7403-4B25-8850-AB67E1FD92AB" +
            "&redirect_uri=https%3A%2F%2Finvoicing.eta.gov.eg%2Flogin" +
            "&response_type=id_token%20token&scope=openid%20profile%20publicportals.bff.api" +
            "&state=gecko1&nonce=gecko2"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 16, 16, 8)
        }
        val title = TextView(this).apply {
            text = "Gecko تجربة — بوابة الضرائب"
            textSize = 15f
            setTextColor(Color.parseColor("#1B5E20"))
        }
        val reload = Button(this).apply {
            text = "إعادة"
            setOnClickListener {
                session.loadUri(startUrl)
            }
        }
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(reload)

        status = TextView(this).apply {
            textSize = 10f
            setTextColor(Color.parseColor("#666666"))
            setPadding(16, 0, 16, 8)
            text = "بيفتح الصفحة..."
        }

        view = GeckoView(this)
        root.addView(bar)
        root.addView(status)
        root.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        runtime = GeckoRuntime.create(this)
        session = GeckoSession()
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                lastUrl = url
                runOnUiThread { status.text = "start: " + short(url) }
            }


            override fun onPageStop(session: GeckoSession, success: Boolean) {
                runOnUiThread {
                    status.text = "end success=" + success + " " + short(lastUrl)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                if (progress == 100) runOnUiThread { status.text = "تم التحميل 100%" }
            }
        }
        session.open(runtime)
        view.setSession(session)
        session.loadUri(startUrl)
    }

    private fun short(u: String): String = if (u.length <= 90) u else u.take(90) + "…"

    override fun onDestroy() {
        try {
            session.close()
        } catch (e: Throwable) {
        }
        super.onDestroy()
    }
}
