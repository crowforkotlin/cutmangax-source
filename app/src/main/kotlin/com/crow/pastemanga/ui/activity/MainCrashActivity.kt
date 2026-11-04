package com.crow.pastemanga.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.crow.pastemanga.MainExceptionHandler
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.mangax.ui.compose.theme.MangaXTheme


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
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            MangaXTheme(MangaXThemeExt.isDarkMode()) {
                com.crow.pastemanga.ui.activity.crash.CrashScreen(
                    exception = MainExceptionHandler.getThrowableFromIntent(intent),
                    onAcceptClick = { moveTaskToBack(true) },
                    onRestartClick = {
                        finish()
                        startActivity(Intent(this, MainActivity::class.java))
                    }
                )
            }
        }
    }
}