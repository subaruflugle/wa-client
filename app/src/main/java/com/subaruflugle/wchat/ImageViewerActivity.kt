package com.subaruflugle.wchat

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity

class ImageViewerActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)
        val path = intent.getStringExtra("path") ?: ""
        val image = findViewById<ImageView>(R.id.viewer_image)
        val bmp = if (path.isNotEmpty()) Avatars.decode(path, 1600) else null
        image.setImageBitmap(bmp)
        findViewById<View>(R.id.viewer_root).setOnClickListener { finish() }
    }
}
