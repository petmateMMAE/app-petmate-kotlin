package mx.petmate.app.ui.business

import android.view.View
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import mx.petmate.app.R

/** Camara del escaner con un boton para salir y el margen de la barra de estado (la de ZXing no trae ninguno). */
class QrScanActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        setContentView(R.layout.activity_qr_scan)
        val close = findViewById<View>(R.id.qr_close)
        close.setOnClickListener { finish() }
        ViewCompat.setOnApplyWindowInsetsListener(close) { view, insets ->
            val top = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            (view.layoutParams as FrameLayout.LayoutParams).topMargin =
                top + view.resources.displayMetrics.density.times(16).toInt()
            view.requestLayout()
            insets
        }
        return findViewById(R.id.zxing_barcode_scanner)
    }
}
