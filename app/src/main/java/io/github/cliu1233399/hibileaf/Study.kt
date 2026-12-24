package io.github.cliu1233399.hibileaf

import android.content.Context
import android.graphics.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*
import android.graphics.Canvas as Sheet

// Textures stay behind the live controls. Only the two translucent corner layers move.
internal class Stationery(context:Context) {
    private val assets=context.assets
    private fun decode(name:String) = assets.open(name).use { requireNotNull(BitmapFactory.decodeStream(it)) }
    val grain=decode("washi.png")
    private val sheet=decode("herbarium.png")
    private val regions=Array(4){ i->
        val w=sheet.width/2;val h=sheet.height/2
        Rect(i%2*w,i/2*h,i%2*w+w,i/2*h+h)
    }
    private val photo=Paint(3)
    private val bounds=RectF()
    fun item(c:Sheet,i:Int,x:Float,y:Float,size:Float,alpha:Int=255) {
        bounds.set(x-size/2,y-size/2,x+size/2,y+size/2)
        photo.alpha=alpha
        c.drawBitmap(sheet,regions[i],bounds,photo)
    }
    fun texture(width:Float,alpha:Int):Paint {
        val shader=BitmapShader(grain,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR)
        shader.setLocalMatrix(Matrix().apply {setScale(width/grain.width,width/grain.width)})
        return Paint(3).also {it.shader=shader;it.alpha=alpha}
    }
    // A small software bitmap supports blurred silhouettes on Android 8 as well.
    val shadow=Bitmap.createBitmap(560,390,Bitmap.Config.ARGB_8888).also { bitmap->
        val c=Sheet(bitmap)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        val r=java.util.Random(95)
        fun branch(x:Float,y:Float,degrees:Float,len:Float,depth:Int) {
            c.save();c.translate(x,y);c.rotate(degrees)
            p.color=0x54444623;p.strokeWidth=depth*2.5f+1f;p.style=Paint.Style.STROKE
            p.maskFilter=BlurMaskFilter(7f,BlurMaskFilter.Blur.NORMAL)
            c.drawLine(0f,0f,len,0f,p)
            if(depth>0) {
                branch(len,0f,10f+r.nextFloat()*18,len*.72f,depth-1)
                branch(len*.65f,0f,-35f-r.nextFloat()*25,len*.64f,depth-1)
            }
            if(depth<=1)repeat(3){i->
                c.save();c.translate(len*(.36f+.32f*i),0f)
                c.rotate(if(i%2==0)45f else -54f)
                val w=34+r.nextFloat()*46
                p.color=0x48423F25;p.style=Paint.Style.FILL
                p.maskFilter=BlurMaskFilter(8+r.nextFloat()*7,BlurMaskFilter.Blur.NORMAL)
                c.drawOval(0f,-w*.25f,w,w*.25f,p)
                c.restore()
            }
            c.restore()
        }
        branch(-50f,73f,5f,154f,3)
        branch(139f,-58f,15f,127f,2)
        branch(-52f,118f,39f,85f,2)
    }
}

internal val LocalPaper=staticCompositionLocalOf<Stationery?>{null}

@Composable internal fun Study(content:@Composable ()->Unit) {
    val context=LocalContext.current
    val preview=LocalInspectionMode.current
    val previewArt=remember(context){ if(preview)Stationery(context) else null }
    val art by produceState<Stationery?>(previewArt,context) {
        if(!preview) value=withContext(Dispatchers.IO) { Stationery(context) }
    }
    CompositionLocalProvider(LocalPaper provides art,content=content)
}

@Composable internal fun StudyBackdrop(){
    val art=LocalPaper.current ?: return
    Canvas(Modifier.fillMaxSize().drawWithCache {
        val paper=art.texture(400.dp.toPx(),116)
        onDrawBehind {
            val c=drawContext.canvas.nativeCanvas
            c.drawRect(0f,0f,size.width,size.height,paper)
            art.item(c,2,9.dp.toPx(),size.height-45.dp.toPx(),147.dp.toPx(),146)
        }
    }){}
    val sway=rememberInfiniteTransition(label="树影").animateFloat(-1f,1f,
        infiniteRepeatable(tween(14500,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="窗边")
    Box(Modifier.fillMaxSize()){
        repeat(2){i->
            Canvas(Modifier.align(if(i==0)androidx.compose.ui.Alignment.TopStart else androidx.compose.ui.Alignment.BottomEnd)
                .size(274.dp,190.dp).graphicsLayer {
                    translationX=(-13+6*sway.value).dp.toPx()*(if(i==0)1 else -1)
                    translationY=(-3+4*sway.value).dp.toPx()
                    rotationZ=if(i==0)2*sway.value else 180f-2*sway.value
                    alpha=if(i==0).66f else .45f
                }) {
                drawContext.canvas.nativeCanvas.drawBitmap(art.shadow,null,RectF(0f,0f,size.width,size.height),Paint(3))
            }
        }
    }
}

internal fun Modifier.paperSurface(strength:Int=102):Modifier = composed {
    val art=LocalPaper.current
    this.drawWithCache {
        val brush=art?.texture(405.dp.toPx(),strength)
        onDrawBehind {if(brush!=null) drawContext.canvas.nativeCanvas.drawRect(0f,0f,size.width,size.height,brush)}
    }
}
