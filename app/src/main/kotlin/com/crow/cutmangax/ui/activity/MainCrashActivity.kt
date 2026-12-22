package com.crow.cutmangax.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.crow.cutmangax.MainExceptionHandler
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.compose.theme.MangaXTheme
import android.graphics.Color as AndroidColor

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.base.ui.activity
 * @Time: 2023/8/2 0:18
 * @Author: CrowForKotlin
 * @Description: CrashActivity
 * @formatter:on
 **************************/
class MainCrashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val darkMode = MangaXThemeExt.isDarkMode()
        val barStyle =
            if (darkMode) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        super.onCreate(savedInstanceState)

        setContent {
            MangaXTheme(darkMode) {
                com.crow.cutmangax.ui.activity.crash.CrashScreen(
                    exception = MainExceptionHandler.getThrowableFromIntent(intent),
                    onAcceptClick = { moveTaskToBack(true) },
                    onRestartClick = {
                        finish()
                        startActivity(Intent(this, MainActivity::class.java))
                    },
                )
            }
        }
    }
}
