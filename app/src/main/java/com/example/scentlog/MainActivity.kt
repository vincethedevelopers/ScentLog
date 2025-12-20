package com.example.scentlog

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.google.android.gms.location.LocationServices
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter

class MainActivity : AppCompatActivity() {

    private lateinit var database: AppDatabase
    private lateinit var adapter: PerfumeAdapter
    private val LOCATION_PERMISSION_REQ_CODE = 1000

    // Variables to hold dialog state temporarily
    private var currentDialogImageUri: Uri? = null
    private var dialogImagePreview: ImageView? = null
    private var perfumeToEdit: Perfume? = null // Null if adding, Not Null if editing

    // Image Picker Launcher
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            // Important: Take persistent permission so we can access this image later, even after reboot
            val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(it, takeFlags)

            currentDialogImageUri = it
            dialogImagePreview?.load(it) { crossfade(true) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // --- FIX: Handle Camera Overlap (Edge-to-Edge) ---
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        // --------------------------------------------------

        database = AppDatabase.getDatabase(this)
        setupRecyclerView()

        findViewById<FloatingActionButton>(R.id.fabAdd).setOnClickListener {
            openPerfumeDialog(null) // Open in Add mode
        }

        findViewById<Button>(R.id.btnExport).setOnClickListener {
            exportDataToFile()
        }

        loadPerfumes()
    }

    private fun setupRecyclerView() {
        // Pass both Edit and Delete actions to adapter
        adapter = PerfumeAdapter(emptyList(),
            onEditClick = { perfume -> openPerfumeDialog(perfume) },
            onDeleteClick = { perfume -> deletePerfume(perfume) }
        )
        val recyclerView = findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
    }

    private fun loadPerfumes() {
        lifecycleScope.launch {
            // Use Dispatchers.IO for DB work, then switch back to Main for UI
            val list = withContext(Dispatchers.IO) { database.perfumeDao().getAll() }
            adapter.updateData(list)
        }
    }

    private fun deletePerfume(perfume: Perfume) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.perfumeDao().delete(perfume) }
            loadPerfumes()
            Toast.makeText(this@MainActivity, "Deleted", Toast.LENGTH_SHORT).show()
        }
    }

    // Unified dialog for both Adding and Editing
    private fun openPerfumeDialog(perfumeToEdit: Perfume?) {
        this.perfumeToEdit = perfumeToEdit
        currentDialogImageUri = perfumeToEdit?.imageUri?.let { Uri.parse(it) } // Reset or load existing image

        val dialogView = layoutInflater.inflate(R.layout.dialog_add_perfume, null)
        val tvTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        val etBrand = dialogView.findViewById<EditText>(R.id.etBrand)
        val etName = dialogView.findViewById<EditText>(R.id.etName)
        val btnSave = dialogView.findViewById<Button>(R.id.btnSave)
        dialogImagePreview = dialogView.findViewById(R.id.ivDialogImagePreview)
        val viewImagePicker = dialogView.findViewById<View>(R.id.viewImagePicker)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        // Set up UI based on mode (Add vs Edit)
        if (perfumeToEdit != null) {
            tvTitle.text = "Edit Perfume"
            btnSave.text = "Update"
            etBrand.setText(perfumeToEdit.brand)
            etName.setText(perfumeToEdit.name)
            currentDialogImageUri?.let { dialogImagePreview?.load(it) }
        } else {
            tvTitle.text = "Add New Scent"
            btnSave.text = "Save & Capture Location"
        }

        // Image Picker Click
        viewImagePicker.setOnClickListener {
            pickImageLauncher.launch(arrayOf("image/*"))
        }

        btnSave.setOnClickListener {
            val brand = etBrand.text.toString()
            val name = etName.text.toString()

            if (brand.isNotEmpty() && name.isNotEmpty()) {
                if (perfumeToEdit == null) {
                    // ADD Mode: Need to fetch location first
                    fetchLocationAndSave(brand, name)
                } else {
                    // EDIT Mode: Keep old location, update other fields
                    updatePerfumeInDb(perfumeToEdit.copy(
                        brand = brand,
                        name = name,
                        imageUri = currentDialogImageUri?.toString()
                    ))
                }
                dialog.dismiss()
            } else {
                Toast.makeText(this, "Please fill brand and name", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.show()
    }

    private fun updatePerfumeInDb(updatedPerfume: Perfume) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { database.perfumeDao().update(updatedPerfume) }
            loadPerfumes()
            Toast.makeText(this@MainActivity, "Updated!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchLocationAndSave(brand: String, name: String) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), LOCATION_PERMISSION_REQ_CODE
            )
            // Important: Don't save yet. User needs to grant permission and click save again.
            return
        }

        LocationServices.getFusedLocationProviderClient(this).lastLocation
            .addOnSuccessListener { location ->
                val locString = location?.let { "${it.latitude}, ${it.longitude}" } ?: "Unknown Location"
                saveNewPerfumeToDb(brand, name, locString)
            }
            .addOnFailureListener {
                saveNewPerfumeToDb(brand, name, "Location Unavailable")
            }
    }

    private fun saveNewPerfumeToDb(brand: String, name: String, loc: String) {
        lifecycleScope.launch {
            val newPerfume = Perfume(
                brand = brand,
                name = name,
                location = loc,
                imageUri = currentDialogImageUri?.toString()
            )
            withContext(Dispatchers.IO) { database.perfumeDao().insert(newPerfume) }
            loadPerfumes()
            Toast.makeText(this@MainActivity, "Saved!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportDataToFile() {
        lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) { database.perfumeDao().getAll() }
            val dataString = StringBuilder()
            list.forEach {
                dataString.append("ID: ${it.id} | Brand: ${it.brand} | Name: ${it.name} | Loc: ${it.location} | Image: ${it.imageUri ?: "None"}\n")
            }
            try {
                val writer = OutputStreamWriter(openFileOutput("scentlog_v2.txt", Context.MODE_PRIVATE))
                writer.write(dataString.toString())
                writer.close()
                Toast.makeText(this@MainActivity, "Exported to scentlog_v2.txt", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this@MainActivity, "Export Failed", Toast.LENGTH_SHORT).show()
            }
        }
    }
}