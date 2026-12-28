package com.cartrack.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.Query

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var locationsText: TextView
    private lateinit var db: FirebaseFirestore
    private var latestLat: Double? = null
    private var latestLng: Double? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        db = FirebaseFirestore.getInstance()
        val settings = FirebaseFirestoreSettings.Builder()
            .setPersistenceEnabled(true)
            .build()
        db.firestoreSettings = settings

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 50, 40, 50)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "Toyota GLi 2017 - CarTrack"
            textSize = 22f
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, 30)
        }

        statusText = TextView(this).apply {
            text = "Status: Ready"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, 30)
        }

        val btnCarMode = Button(this).apply {
            text = "1. START CAR MODE (For GLi Screen)"
            setBackgroundColor(Color.parseColor("#1B5E20"))
            setTextColor(Color.WHITE)
            setPadding(20, 30, 20, 30)
        }

        val btnStopCarMode = Button(this).apply {
            text = "STOP CAR MODE"
            setBackgroundColor(Color.parseColor("#B71C1C"))
            setTextColor(Color.WHITE)
            setPadding(20, 20, 20, 20)
        }

        val btnOwnerMode = Button(this).apply {
            text = "2. CHECK CAR LOCATION (Owner Mode)"
            setBackgroundColor(Color.parseColor("#0D47A1"))
            setTextColor(Color.WHITE)
            setPadding(20, 30, 20, 30)
        }

        val btnOpenMap = Button(this).apply {
            text = "OPEN LATEST IN GOOGLE MAPS"
            setBackgroundColor(Color.parseColor("#E65100"))
            setTextColor(Color.WHITE)
            setPadding(20, 25, 20, 25)
        }

        locationsText = TextView(this).apply {
            text = "Tap 'Check Car Location' to view synced GPS logs..."
            textSize = 15f
            setTextColor(Color.BLACK)
            setPadding(0, 30, 0, 0)
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(btnCarMode)
        layout.addView(TextView(this).apply { height = 20 })
        layout.addView(btnStopCarMode)
        layout.addView(TextView(this).apply { height = 40 })
        layout.addView(btnOwnerMode)
        layout.addView(TextView(this).apply { height = 20 })
        layout.addView(btnOpenMap)
        layout.addView(locationsText)
        scrollView.addView(layout)
        setContentView(scrollView)

        val prefs = getSharedPreferences("CarTrackPrefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("car_mode_active", false)) {
            statusText.text = "Status: CAR MODE ACTIVE (Auto-Recording GPS)"
            startTrackingService()
        }

        btnCarMode.setOnClickListener {
            if (checkAndRequestPermissions()) {
                prefs.edit().putBoolean("car_mode_active", true).apply()
                startTrackingService()
                statusText.text = "Status: CAR MODE ACTIVE (Recording & Offline Sync On)"
                Toast.makeText(this, "Car Mode Started!", Toast.LENGTH_SHORT).show()
            }
        }

        btnStopCarMode.setOnClickListener {
            prefs.edit().putBoolean("car_mode_active", false).apply()
            stopService(Intent(this, LocationService::class.java))
            statusText.text = "Status: Car Mode Stopped"
            Toast.makeText(this, "Car Mode Stopped", Toast.LENGTH_SHORT).show()
        }

        btnOwnerMode.setOnClickListener {
            fetchLatestLocations()
        }

        btnOpenMap.setOnClickListener {
            if (latestLat != null && latestLng != null) {
                val uri = Uri.parse("geo:$latestLat,$latestLng?q=$latestLat,$latestLng(Toyota+GLi)")
                val mapIntent = Intent(Intent.ACTION_VIEW, uri)
                startActivity(mapIntent)
            } else {
                Toast.makeText(this, "First tap 'Check Car Location'", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startTrackingService() {
        val serviceIntent = Intent(this, LocationService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun fetchLatestLocations() {
        locationsText.text = "Loading synced locations from Firebase..."
        db.collection("gli_locations")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(10)
            .get()
            .addOnSuccessListener { documents ->
                if (documents.isEmpty) {
                    locationsText.text = "No locations recorded yet."
                } else {
                    val sb = StringBuilder("Last 10 Synced Locations:\n\n")
                    var first = true
                    for (doc in documents) {
                        val lat = doc.getDouble("lat")
                        val lng = doc.getDouble("lng")
                        val speed = doc.getLong("speed_kmh") ?: 0
                        val time = doc.getString("time") ?: ""
                        if (first && lat != null && lng != null) {
                            latestLat = lat
                            latestLng = lng
                            first = false
                        }
                        sb.append("Time: $time\nSpeed: $speed km/h\nCoords: $lat, $lng\n-----------------\n")
                    }
                    locationsText.text = sb.toString()
                }
            }
            .addOnFailureListener { e ->
                locationsText.text = "Error: ${e.message}"
            }
    }

    private fun checkAndRequestPermissions(): Boolean {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = permissions.filter {
            ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
            return false
        }
        return true
    }
}
