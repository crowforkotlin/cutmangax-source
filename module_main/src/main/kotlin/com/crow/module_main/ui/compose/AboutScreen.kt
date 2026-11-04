package com.crow.module_main.ui.compose

import android.util.DisplayMetrics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.crow.base.tools.extensions.log
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.R
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withContext
import kotlin.reflect.jvm.internal.impl.descriptors.Visibilities.Local

@Composable
fun AboutScreen() {
    val content = LocalContext.current
    val libs = remember(calculation = Libs.Builder().withContext(content).build()::libraries)
    val lazyState = rememberLazyListState()
    LazyColumn(
        state = lazyState,
        modifier = Modifier
            .fillMaxSize()
    ) {
        items(libs) { library ->
            Card {
                Column {
                    Text(text = library.name)
                    Text(text = library.website.toString())
                    Text(text = library.tag.toString())
                }
                Spacer(Modifier.padding(10.dp))
            }
        }
    }
}

@Preview
@Composable
fun PreView() {
    MangaXTheme {
        val libs = listOf(1,2,3)
        val lazyState = rememberLazyListState()
        LazyColumn(
            state = lazyState,
            modifier = Modifier
                .fillMaxSize()
        ) {
            items(libs) { library ->
                Card(
                    modifier = Modifier
                        .border(
                            width = 1.dp,
                            color = Color.Gray,
                            shape = RoundedCornerShape(999.dp)
                        )
                ) {
                    Column { Text(text = library.toString()) }
                    Spacer(Modifier.padding(10.dp))
                }
            }
        }
    }
}