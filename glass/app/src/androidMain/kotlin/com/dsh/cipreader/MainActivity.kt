package com.dsh.cipreader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dsh.cipreader.core.PlatformContext
import com.dsh.cipreader.ui.CipApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 注入 applicationContext（设置存储 / assets / MediaStore 导出依赖），
        // 必须在首次 Compose 组合（CipSession/AppState 初始化）之前完成。
        PlatformContext.init(this)
        setContent {
            CipApp()
        }
    }
}
