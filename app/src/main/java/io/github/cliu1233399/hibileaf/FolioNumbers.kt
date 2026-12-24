package io.github.cliu1233399.hibileaf

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.PathParser

/** High contrast sloping figures drawn on a 50 x 76 grid. */
internal object FolioNumbers {
    private val figures = listOf(
        "M25 0 C42 0 48 16 48 37 C48 58 40 76 24 76 C8 76 2 60 2 39 C2 18 10 0 25 0 Z "+
        "M25 1.4 C14 1.4 13 21 13 41 C13 63 15 74.6 24 74.6 C35 74.6 37 54 37 34 C37 13 35 1.4 25 1.4 Z",
        "M6 17 Q22 10 32 0 H33 V66 Q33 73 47 73 V75 H6 V73 Q23 73 23 66 V10 Q14 16 6 18.6 Z",
        "M3 24 C1 10 13 0 26 0 C39 0 47 7 47 18 C47 36 26 41 6 66 H32 Q44 66 47 54 H49 L45 75 H0 V72 C17 45 36 38 36 17 C36 -5 9 0 7 16 C17 14 17 29 8 28 Q4 28 3 24 Z",
        "M4 15 C5 4 17 0 26 0 C52 0 54 28 26 34 C56 34 56 76 22 76 C10 76 1 69 1 61 C1 52 13 52 13 60 C13 65 9 67 6 65 C10 78 37 80 37 54 Q37 32 14 36 L14 34 C38 33 43 1 23 2 C14 2 9 6 8 10 C17 9 17 21 10 21 Q4 21 4 15 Z",
        "M35 0 H39 V52 H50 V55 H39 V75 H29 V55 H-1 V53 Z M29 12 L2 52 H29 Z",
        "M10 1 H45 L42 10 H11 L7 32 C25 21 48 28 48 49 C48 66 36 76 20 76 C-2 76 -4 55 6 55 C13 55 14 66 6 66 C12 80 37 77 37 52 C37 32 21 26 5 35 Z",
        "M45 1 C19 6 14 28 13 41 C21 23 48 29 48 51 C48 83 1 88 2 47 C2 20 20 2 45 0 Z M13 51 C13 86 38 81 38 52 C38 23 13 28 13 51 Z",
        "M4 1 H49 V3 C30 33 24 46 24 75 H12 C12 49 26 34 42 10 H17 Q4 10 2 23 H0 Z",
        "M15 39 C-8 26 1 0 26 0 C50 0 54 24 33 34 C60 49 49 76 23 76 C-1 76 -8 50 15 39 Z M31 33 C43 24 43 1.5 26 1.5 C6 2 8 21 31 33 Z M17 40 C3 51 6 74.5 24 74.5 C44 74 47 55 17 40 Z",
        "M4 75 C29 69 36 49 37 35 C29 53 2 47 2 25 C2 -7 49 -12 48 29 C48 55 30 74 4 76 Z M37 25 C37 -10 12 -5 12 24 C12 53 37 48 37 25 Z"
    ).map { requireNotNull(PathParser.createPathFromPathData(it)).apply {fillType=Path.FillType.EVEN_ODD} }

    fun draw(c:Canvas,value:String,x:Float,y:Float,w:Float,h:Float,p:Paint){
        val shear=17f
        c.save()
        c.translate(x,y)
        c.scale(w/(value.length*52f-2+shear),h/76f)
        c.translate(shear,0f);c.skew(-shear/76,0f)
        for(digit in value) {
            c.drawPath(figures[digit.digitToInt()],p)
            c.translate(52f,0f)
        }
        c.restore()
    }
}
