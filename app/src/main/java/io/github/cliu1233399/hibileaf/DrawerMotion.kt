package io.github.cliu1233399.hibileaf

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt

/** Unitless reveal, linear while crossing and tangent to the stack at either end. */
fun reveal(fraction:Float):Float {
    val t=fraction.coerceIn(0f,1f)
    val edge=.14f
    val near=min(t,1f-t)
    val eased=if(near<edge) near*near/(2f*edge) else near-edge/2f
    val value=eased/(1f-edge)
    return if(t<=.5f)value else 1f-value
}

fun fadeIn(start:Float,end:Float,value:Float):Float {
    val t=((value-start)/(end-start)).coerceIn(0f,1f)
    return t*t*(3-2*t)
}

// Inward and outward pinches cover the same distance in log space. Keep the
// last part of the reveal for the release, even on a very large pinch.
internal fun pinchProgress(scale:Float, level:Int):Float {
    val delta = -ln(scale.coerceIn(.5f,2f))
    if ((level == 0 && delta < 0) || (level == 2 && delta > 0)) return 0f
    val travel = ((abs(delta) - .025f) / .43f).coerceIn(0f,.72f)
    return if (delta < 0) -travel else travel
}

internal const val COMMIT_PINCH = .38f

/** Change the date and labels only when the neighbouring files are tucked away. */
internal class LevelFrame(progress:Float) {
    val incoming = progress >= .44f
    val settle = fadeIn(0f,.3f,progress)
    val gather = fadeIn(0f,.41f,progress) * (1f - fadeIn(.47f,.95f,progress))
    val soft = fadeIn(.04f,.39f,progress) * (1f - fadeIn(.55f,1f,progress))
    val tabs = 1f - fadeIn(.24f,.41f,progress) + fadeIn(.47f,.84f,progress)
    // A pinch can be held indefinitely at the hand-off. Never leave a blank sheet.
    val ink = 1f - .5f * (fadeIn(.31f,.44f,progress) - fadeIn(.44f,.59f,progress))
}

/**
 * Keep the visible neighbours identical at both ends of a return trip.
 * For long trips only the middle slots represent more than one day.
 */
internal class ReturnTrip(from:Float) {
    val skipped = (from.toInt() - 10).coerceAtLeast(0)
    val start = from - skipped
    val duration = (365 + start * 68).roundToInt().coerceIn(365,1060)
    fun index(slot:Int) = slot + (skipped * ((slot - 3) / 4f).coerceIn(0f,1f)).roundToInt()
    fun interrupt(slot:Float):Float {
        val nearest = slot.roundToInt()
        return index(nearest) + (slot - nearest)
    }
    fun position(slot:Float):Float {
        val day = slot.toInt()
        return index(day) + (slot-day) * (index(day+1)-index(day))
    }
}

/**
 * Distance is positive for more recent folders. Adjacent folders share a seam:
 * bottom(d) == top(d+1). The hit regions and ink use these same coordinates.
 */
class DrawerMotion(val card:Float,val gap:Float) {
    fun top(distance:Float)=distance*gap+reveal(distance)*(card-gap)
    fun bottom(distance:Float)=top(distance+1f)
    fun opening(distance:Float)=reveal(1f-abs(distance))
    fun widthScale(distance:Float):Float {
        val d=abs(distance)
        return 1f-.061f*(if(d<1f) d*d*(2f-d) else d)
    }
}

/** Preserve the date at small sizes. Extra space first reveals the sentence, then the footer. */
class PaperLayout(height:Float) {
    val rim=13f*fadeIn(0f,100f,height)
    val content=height-rim
    val title=min(content,content*.37f+47f*(1f-content/300f).coerceIn(0f,1f))
    val sentence=min(content-title,maxOf(48f,content*.195f))
    val footer=(content-title-sentence).coerceAtLeast(0f)
    val rule1=rim+title
    val rule2=rule1+sentence
    val titleMid=rim+title*(.5f+.073f*fadeIn(100f,285f,content))
    val sentenceAlpha=fadeIn(24f,46f,sentence)
    val detailsAlpha=fadeIn(29f,61f,footer)
    val stampSize=min(139f,footer*.903f)
}
