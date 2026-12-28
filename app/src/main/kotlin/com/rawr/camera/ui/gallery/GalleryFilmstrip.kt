package com.rawr.camera.ui.gallery

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.storage.RawrCaptureMedia
import com.rawr.camera.ui.GlassSelectedBorder

/**
 * Synced OriginOS-style bottom filmstrip for fast browsing across nearby captures.
 * Active frame enlarges gently with the user's Prism/custom accent border.
 */
@Composable
internal fun GalleryFilmstrip(
    items: List<RawrCaptureMedia>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.size <= 1) return
    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        val target = (currentIndex - 2).coerceAtLeast(0)
        runCatching { listState.animateScrollToItem(target) }
    }
    LazyRow(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("gallery_filmstrip"),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 24.dp)
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            val active = index == currentIndex
            val context = LocalContext.current
            val thumb by produceState<Bitmap?>(GalleryImageCache.peekThumb(item.preview), item.id) {
                value = GalleryImageCache.loadThumb(context, item.preview, 140)
            }
            val shape = RoundedCornerShape(if (active) 9.dp else 6.dp)
            Box(
                modifier = Modifier
                    .animateContentSize()
                    .size(width = if (active) 40.dp else 30.dp, height = if (active) 46.dp else 38.dp)
                    .padding(horizontal = if (active) 2.dp else 0.dp)
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.08f), shape)
                    .then(
                        if (active) Modifier.border(1.4.dp, GlassSelectedBorder, shape)
                        else Modifier.border(0.5.dp, Color.White.copy(alpha = 0.14f), shape)
                    )
                    .clickable { onSelect(index) }
            ) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.preview.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (item.isRawOnly) {
                    Text(
                        text = "R",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                            .padding(horizontal = 3.dp)
                    )
                }
                if (item.isBurst) {
                    Text(
                        text = "${item.burstCount}",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                            .padding(horizontal = 3.dp)
                    )
                }
            }
        }
    }
}
