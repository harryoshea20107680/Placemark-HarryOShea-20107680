package org.wit.placemark

import android.net.Uri
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.CopyrightOverlay
import org.wit.placemark.models.PlacedMark
import timber.log.Timber
import org.osmdroid.util.BoundingBox
import android.content.Intent
import android.widget.Button
import androidx.activity.result.contract.ActivityResultContracts


class MapListActivity : ComponentActivity() {

    private lateinit var mapView: MapView

    private lateinit var txtTitle: TextView
    private lateinit var txtDescription: TextView
    private lateinit var imgPlace: ImageView

    private var selectedPlacemark: PlacedMark? = null

    private lateinit var editButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Set the OSMDroid user agent
        Configuration.getInstance().userAgentValue = packageName

        setContentView(R.layout.activity_map_list)

        // Initialise views
        mapView = findViewById(R.id.mapList)
        txtTitle = findViewById(R.id.mapTitleText)
        txtDescription = findViewById(R.id.mapDescText)
        imgPlace = findViewById(R.id.mapImageView)

        findViewById<Button>(R.id.backToMainButton)
            .setOnClickListener {
                finish()
            }


        editButton = findViewById(R.id.editSelectedButton)

// Disable editing until a marker is selected
        editButton.isEnabled = false

        editButton.setOnClickListener {

            val placemark = selectedPlacemark
                ?: return@setOnClickListener

            val intent = Intent(
                this,
                AddEditActivity::class.java
            ).putExtra("id", placemark.id)

            editLauncher.launch(intent)
        }

        // Configure OpenStreetMap
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)

        // Display OpenStreetMap attribution
        mapView.overlays.add(CopyrightOverlay(this))

        // Load saved placemark markers
        loadMarkers()
    }

    private val editLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            // Refresh markers after returning from AddEditActivity
            loadMarkers()

            // Refresh the selected placemark details
            val updated = selectedPlacemark?.id?.let {
                AppData.placemarks.findOne(it)
            }

            if (updated != null) {
                selectedPlacemark = updated
                displayPlace(updated)
            } else {
                selectedPlacemark = null
                editButton.isEnabled = false

                txtTitle.text = "Select a placemark"
                txtDescription.text =
                    "Tap a map marker to view its details."
                imgPlace.setImageDrawable(null)
            }
        }

    private fun loadMarkers() {

        // Remove existing map markers before reloading
        mapView.overlays.removeAll { it is Marker }

        val placemarks = AppData.placemarks.findAll()

        if (placemarks.isEmpty()) {

            selectedPlacemark = null
            editButton.isEnabled = false

            txtTitle.text = "No placemarks found"

            txtDescription.text =
                "Add a placemark from the main menu to see it on the map."

            // Clear the image
            imgPlace.setImageDrawable(null)

            // Display a default map location (Waterford)
            mapView.controller.setZoom(12.0)

            mapView.controller.setCenter(
                GeoPoint(52.245954, -7.139539)
            )

            mapView.invalidate()

            Timber.i("MapListActivity: No placemarks available")

            return
        }

        placemarks.forEach { placemark ->

            val position = GeoPoint(
                placemark.x, // Latitude
                placemark.y  // Longitude
            )

            val marker = Marker(mapView).apply {
                this.position = position
                title = placemark.title
                snippet = placemark.desc

                setAnchor(
                    Marker.ANCHOR_CENTER,
                    Marker.ANCHOR_BOTTOM
                )
            }

            marker.setOnMarkerClickListener { _, _ ->

                // Remember the selected placemark
                selectedPlacemark = placemark

                // Enable the Edit button
                editButton.isEnabled = true

                // Display the placemark information
                displayPlace(placemark)

                Timber.d(
                    "Selected placemark for editing: %s",
                    placemark.title
                )

                true
            }

            mapView.overlays.add(marker)
        }


        when (placemarks.size) {

            0 -> {
                // Default location: Waterford
                mapView.controller.setZoom(12.0)

                mapView.controller.setCenter(
                    GeoPoint(52.245954, -7.139539)
                )
            }

            1 -> {
                // Centre on the only placemark
                val placemark = placemarks.first()

                mapView.controller.setZoom(15.0)

                mapView.controller.setCenter(
                    GeoPoint(placemark.x, placemark.y)
                )
            }

            else -> {
                // Collect the locations of all placemarks
                val points = placemarks.map { placemark ->
                    GeoPoint(placemark.x, placemark.y)
                }

                // Calculate the bounding box
                val boundingBox = BoundingBox.fromGeoPoints(points)

                // Wait until the map layout is complete
                mapView.post {
                    val padding = (48 * resources.displayMetrics.density).toInt()

                    mapView.zoomToBoundingBox(
                        boundingBox,
                        false,
                        padding
                    )
                }
            }
        }

        mapView.invalidate()
    }

    private fun displayPlace(placemark: PlacedMark) {

        txtTitle.text = placemark.title
        txtDescription.text = placemark.desc

        val imageUri = placemark.imageUri

        if (!imageUri.isNullOrBlank()) {
            imgPlace.setImageURI(Uri.parse(imageUri))
        } else {
            imgPlace.setImageResource(
                android.R.drawable.ic_menu_gallery
            )
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        mapView.onDetach()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()

        mapView.tileProvider.clearTileCache()
        mapView.invalidate()
    }
}
