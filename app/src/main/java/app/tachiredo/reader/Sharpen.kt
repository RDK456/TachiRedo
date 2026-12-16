package app.tachiredo.reader

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.view.View
import androidx.annotation.RequiresApi

/** Sharpens what the reader draws, on the graphics chip: each pixel is pushed away from the average of its four neighbours. */
@RequiresApi(33)
object Sharpen {
    private const val SHADER = """
        uniform shader content;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            half3 around = (content.eval(p + float2(1, 0)).rgb + content.eval(p - float2(1, 0)).rgb +
                content.eval(p + float2(0, 1)).rgb + content.eval(p - float2(0, 1)).rgb) * 0.25;
            return half4(clamp(c.rgb + (c.rgb - around) * 0.7, half3(0), half3(c.a)), c.a);
        }
    """

    fun apply(view: View, on: Boolean) {
        view.setRenderEffect(if (on) RenderEffect.createRuntimeShaderEffect(RuntimeShader(SHADER), "content") else null)
    }
}
