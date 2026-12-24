package io.github.cliu1233399.hibileaf

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.*
import java.time.LocalDate
import kotlin.math.*

fun Context.exportPdf(book:Journal,lower:LocalDate,upper:LocalDate,uri:Uri) {
    val t=JournalText(this)
    val entries=book.entries.values.filter {it.written && it.date in lower..upper}.sortedBy { it.date }
    require(entries.isNotEmpty())
    val pen=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {color=0xFF503E31.toInt();typeface=Typeface.SERIF;textSize=21f}
    var number=0
    val doc=PdfDocument()
    try {
        for(e in entries){
            val layout=StaticLayout.Builder.obtain(e.body,0,e.body.length,pen,505).setLineSpacing(0f,1.6f).build()
            val length=max(layout.height.toFloat(),(e.items.maxOfOrNull {it.y+it.size*.72f} ?: 0f)*595f)
            var start=0
            do {
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,++number).create())
                val c=page.canvas
                try {
                    c.drawColor(paperColors[e.paper].opaque())
                    val header=TextPaint(pen).apply { textSize=25f }
                    c.drawText(t.date(e.date)+"   "+t.weekday(e.date),44f,61f,header)
                    c.art(0,e.mood,413f,50f,34f);c.art(1,e.sky,464f,50f,34f);c.art(2,e.seal,526f,48f,50f)
                    header.textSize=16f;header.color=0xFF875E42.toInt()
                    c.drawText(TextUtils.ellipsize(e.caption,header,505f,TextUtils.TruncateAt.END).toString(),45f,98f,header)
                    c.drawLine(45f,116f,550f,116f,header)
                    c.drawText("${t[R.string.app_name]}    /    $number",45f,810f,header)
                    var end=start+650
                    if(end<layout.height) end=max(start+1,layout.getLineTop(layout.getLineForVertical(end)))
                    c.save()
                    c.translate(0f,131f-start)
                    c.clipRect(0,start,595,end)
                    if(e.paper==1 || e.paper==2) {
                        header.color=0x216A6045
                        val step=if(e.paper==1)34 else 17
                        for(y in start+step..end step step)c.drawLine(45f,y.toFloat(),550f,y.toFloat(),header)
                        if(e.paper==2)for(x in 45..550 step step)c.drawLine(x.toFloat(),start.toFloat(),x.toFloat(),end.toFloat(),header)
                    }
                    c.save();c.translate(45f,0f);layout.draw(c);c.restore()
                    for(a in e.items) {
                        val y=a.y*595;val w=a.size*595
                        if(y+w<start || y-w>end)continue
                        val bmp=if(a.photo=="")null else requireNotNull(loadPhoto(media(a.photo),1100))
                        c.save();c.translate(a.x*595,y);c.rotate(a.degrees)
                        c.cutout(a,bmp,w);c.restore()
                    }
                    c.restore()
                    start=end
                } finally { doc.finishPage(page) }
            }while(start<length)
        }
        contentResolver.openOutputStream(uri,"wt")!!.use {doc.writeTo(it)}
    } finally { doc.close() }
}
