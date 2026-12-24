package io.github.cliu1233399.hibileaf

import android.graphics.*
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as Ink
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

val ink = Ink(0xFF333621)
val faint = Ink(0xFF6A6B52)
val milk = Ink(0xFFFCFAF2)
val rust = Ink(0xFF82603B)
val moss = Ink(0xFF5F6948)
val moodColors = listOf(0xF8CA75,0xBBCEB0,0xF2B59C,0xF8D396,0xDDC3CF,0xBAD2C7,
    0xC8C6DB,0xCCC8BC,0xB2C6D6,0xEDC19A,0xE69882,0xD4C8B6)
val paperColors = listOf(0xFFFCF4,0xFFFDF6,0xFBFAEF,0xF3E4C9)
fun Int.opaque() = this or 0xFF000000.toInt()

// Artwork uses a 100 by 100 coordinate system, also used in print.
fun Canvas.art(type: Int, n: Int, cx: Float, cy: Float, width: Float, p: Paint = Paint(3)) {
    if(n < 0) return
    save()
    translate(cx-width/2,cy-width/2)
    scale(width/100,width/100)
    val brown=0x614637; val gold=0xF6BF55; val pink=0xE59179
    val green=0x788A5E; val blue=0x8AAEB8; val white=0xFFFDF4
    fun color(c: Int, w: Float=0f) {
        p.color=c.opaque(); p.strokeWidth=w; p.strokeCap=Paint.Cap.ROUND; p.strokeJoin=Paint.Join.ROUND
        p.style=if(w==0f) Paint.Style.FILL else Paint.Style.STROKE
    }
    fun dot(x:Int,y:Int,r:Int,c:Int,w:Float=0f) {
        color(c,w); drawCircle(x.toFloat(),y.toFloat(),r.toFloat(),p)
    }
    fun line(x:Int,y:Int,a:Int,b:Int,c:Int=brown,w:Float=4f) {
        color(c,w); drawLine(x.toFloat(),y.toFloat(),a.toFloat(),b.toFloat(),p)
    }
    fun curve(x:Int,y:Int,a:Int,b:Int,u:Int,v:Int,c:Int=brown,w:Float=4f) {
        color(c,w); drawPath(Path().apply { moveTo(x.toFloat(),y.toFloat())
            quadTo(a.toFloat(),b.toFloat(),u.toFloat(),v.toFloat()) },p)
    }
    fun cloud() {
        dot(29,49,18,0xD0DCDB); dot(48,39,25,0xD0DCDB); dot(71,49,18,0xD0DCDB)
        color(0xD0DCDB); drawRoundRect(22f,45f,78f,67f,8f,8f,p)
    }
    fun sun() {
        for(i in 0..7) { line(50,6,50,14,gold,5f); rotate(45f,50f,50f) }
        dot(50,50,27,gold)
    }
    when(type) {
        0 -> {
            dot(50,50,43,moodColors[n]); dot(50,50,42,brown,3f)
            dot(24,60,6,pink); dot(76,60,6,pink)
            for (x in listOf(33,67)) {
                when(n) {
                    0,2,5 -> curve(x-7,46,x,if(n==5)55 else 35,x+7,46)
                    7,10 -> line(x-6,45,x+5,45)
                    else -> dot(x,44,if(n==3)6 else 4,brown)
                }
                if(n==3) dot(x-1,42,2,white)
                if(n==4 || n==8) line(x,50,x,58,blue,5f)
            }
            when(n) {
                0,2,4 -> curve(37,60,50,80,63,60)
                7 -> line(43,65,57,65)
                8,9,10 -> curve(39,69,50,53,61,69)
                11 -> dot(50,65,5,brown,3f)
                else -> curve(41,62,50,69,59,62)
            }
            if(n==10) {line(25,30,40,37);line(60,37,75,30)}
            if(n==6 || n==9) { line(25,33,38,27); line(62,27,75,33) }
        }
        1 -> when(n) {
            0 -> sun()
            1 -> {save();scale(.68f,.68f); translate(38f,0f); sun();restore();translate(-3f,14f);cloud()}
            2 -> { translate(0f,8f);cloud() }
            3,4,5 -> {
                translate(0f,-6f); cloud()
                for(i in 0..if(n==4)4 else 2) {
                    val x=29+i*if(n==4)12 else 22
                    line(x,76,x-6,89,blue,5f)
                }
                if(n==5) {line(55,52,43,74,gold,9f);line(43,74,59,74,gold,9f);line(59,74,49,92,gold,9f)}
            }
            6 -> repeat(6) {line(50,50,50,8,blue);line(50,25,38,15,blue);line(50,25,62,15,blue);rotate(60f,50f,50f)}
            7 -> {line(9,45,64,45,blue,6f);curve(64,45,92,37,73,23,blue,6f);line(23,61,76,61,blue,6f);curve(76,61,98,65,79,79,blue,6f)}
            8 -> repeat(4){ line(13+it%2*9,27+it*14,78+it%2*9,27+it*14,blue,6f) }
            9 -> listOf(pink,gold,green,blue).forEachIndexed { i,c ->
                color(c,8f); val r=44f-i*9;drawArc(50-r,71-r,50+r,71+r,180f,180f,false,p)
            }
        }
        else -> when(n) {
            0 -> {
                color(0xC77B44); drawPath(Path().apply {moveTo(22f,78f)
                    quadTo(11f,28f,84f,10f);quadTo(93f,77f,22f,78f)},p)
                line(12,89,71,27,white,3f); line(40,58,39,36,white,2f);line(49,50,70,48,white,2f)
            }
            1 -> {
                dot(75,60,14,0xAD6949,7f);color(0xBD7853);drawRoundRect(14f,36f,72f,85f,13f,13f,p)
                color(white); drawOval(14f,29f,72f,47f,p);color(brown);drawOval(19f,34f,67f,45f,p)
                curve(31,23,24,17,32,8,0xAA9587);curve(51,24,45,17,52,9,0xAA9587)
            }
            2 -> {
                color(gold);drawPath(Path().apply {moveTo(51f,9f);cubicTo(36f,47f,55f,68f,91f,61f)
                    cubicTo(60f,127f,-32f,57f,51f,9f)},p)
                repeat(4){line(72,26,72,14,gold,5f);rotate(90f,72f,26f)}
            }
            3 -> {repeat(6){dot(50,24,17,pink);rotate(60f,50f,50f)};dot(50,50,16,0xFFE3A1)}
            4 -> {translate(0f,9f);cloud();dot(39,46,3,brown);dot(61,46,3,brown);curve(45,53,50,59,55,53)}
            5 -> {dot(18,42,10,brown);dot(39,25,11,brown);dot(64,25,11,brown);dot(83,43,10,brown)
                dot(50,61,20,brown);dot(36,71,15,brown);dot(64,71,15,brown)}
            6 -> {dot(50,50,39,0xAB6250,3f);dot(50,50,32,0xAB6250,2f)
                repeat(3){line(7,40+it*10,93,40+it*10,0xAB6250,3f)}}
            else -> {
                curve(45,89,41,51,71,26,green,5f)
                color(green); drawPath(Path().apply{moveTo(46f,67f);quadTo(10f,66f,9f,30f)
                    quadTo(42f,30f,46f,67f);moveTo(54f,48f);quadTo(48f,14f,90f,12f)
                    quadTo(89f,48f,54f,48f)},p)
                line(28,48,46,67,white,2f);line(54,48,73,29,white,2f)
            }
        }
    }
    restore()
}

@Composable fun Mark(type:Int,n:Int,size:Int=28) {
    Canvas(Modifier.size(size.dp)) { drawContext.canvas.nativeCanvas.art(type,n,center.x,center.y,this.size.width) }
}

private val thumbnails = android.util.LruCache<String,Bitmap>(24)
@Suppress("DEPRECATION")
fun loadPhoto(f:File,limit:Int): Bitmap? {
    val key=f.name + "-"+limit
    if(limit<=280) thumbnails.get(key)?.let { return it }
    val result = runCatching {
        if(Build.VERSION.SDK_INT>=28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { decoder,info,_ ->
            val s=info.size
            decoder.setTargetSampleSize(max(1,ceil(max(s.width,s.height)/limit.toDouble()).toInt()))
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        } else {
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            BitmapFactory.decodeFile(f.path,opts)
            opts.inJustDecodeBounds=false; opts.inSampleSize=1
            while(max(opts.outHeight,opts.outWidth)/opts.inSampleSize>limit) opts.inSampleSize*=2
            val bmp=BitmapFactory.decodeFile(f.path,opts) ?: return null
            val exif=runCatching { android.media.ExifInterface(f.path).getAttributeInt("Orientation",1) }.getOrDefault(1)
            val matrix=Matrix().apply {
                if (exif in listOf(2,4,5,7)) postScale(-1f,1f)
                postRotate(when(exif){3,4->180f;5,8->270f;6,7->90f;else->0f})
            }
            Bitmap.createBitmap(bmp,0,0,bmp.width,bmp.height,matrix,true)
        }
    }.getOrNull()
    if(result!=null && limit<=280) thumbnails.put(key,result)
    return result
}

fun Canvas.cutout(a:Cutout, bitmap:Bitmap?, width:Float) {
    if(a.photo.isEmpty()) { art(2,a.stamp,0f,0f,width); return }
    val p=Paint(3)
    val h=width/2
    val pad=when(a.frame){0->width*.055f;1->width*.09f;else->0f}
    val bottom=if(a.frame==0) width*.16f else pad
    val radius=if(a.frame==2) width*.048f else width*.012f
    p.color=0x18000000; drawRoundRect(-h+2,-h+4,h+2,h+4,radius,radius,p)
    p.color=0xFFFFFEF9.toInt(); drawRoundRect(-h,-h,h,h,radius,radius,p)
    if(a.frame==1) repeat(4){
        for(i in 0..11) drawCircle((i-5.5f)*width/12f,-h,width*.023f,p)
        rotate(90f)
    }
    if(bitmap!=null) {
        val area=RectF(-h+pad,-h+pad,h-pad,h-bottom)
        val scale=max(area.width()/bitmap.width,area.height()/bitmap.height)
        val x=(bitmap.width-area.width()/scale)/2; val y=(bitmap.height-area.height()/scale)/2
        save(); clipPath(Path().apply { addRoundRect(area,radius,radius,Path.Direction.CW) })
        drawBitmap(bitmap,Rect(x.toInt(),y.toInt(),bitmap.width-x.toInt(),bitmap.height-y.toInt()),area,p)
        restore()
    }
}
