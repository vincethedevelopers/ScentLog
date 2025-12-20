package com.example.scentlog

import android.graphics.Color
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.RoundedCornersTransformation

class PerfumeAdapter(
    private var perfumes: List<Perfume>,
    private val onEditClick: (Perfume) -> Unit,
    private val onDeleteClick: (Perfume) -> Unit
) : RecyclerView.Adapter<PerfumeAdapter.PerfumeViewHolder>() {

    class PerfumeViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivImage: ImageView = view.findViewById(R.id.ivPerfumeImage)
        val tvBrand: TextView = view.findViewById(R.id.tvBrand)
        val tvName: TextView = view.findViewById(R.id.tvName)
        val tvLocation: TextView = view.findViewById(R.id.tvLocation)
        val btnEdit: ImageView = view.findViewById(R.id.btnEdit)
        val btnDelete: ImageView = view.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PerfumeViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_perfume, parent, false)
        return PerfumeViewHolder(view)
    }

    override fun onBindViewHolder(holder: PerfumeViewHolder, position: Int) {
        val perfume = perfumes[position]
        holder.tvBrand.text = perfume.brand
        holder.tvName.text = perfume.name
        holder.tvLocation.text = "📍 ${perfume.location.take(20)}${if(perfume.location.length > 20) "..." else ""}"

        // --- FIXED IMAGE LOADING LOGIC ---
        if (perfume.imageUri != null) {
            // 1. Clear any grey tint from previous items (Critical!)
            holder.ivImage.clearColorFilter()

            // 2. Load the real image
            holder.ivImage.load(Uri.parse(perfume.imageUri)) {
                crossfade(true)
                transformations(RoundedCornersTransformation(12f))
            }
        } else {
            // 1. Load the default "Gallery" icon
            holder.ivImage.load(android.R.drawable.ic_menu_gallery)

            // 2. Apply the grey tint to the ImageView itself (NOT inside .load)
            holder.ivImage.setColorFilter(Color.LTGRAY)
        }
        // ---------------------------------

        holder.btnEdit.setOnClickListener { onEditClick(perfume) }
        holder.btnDelete.setOnClickListener { onDeleteClick(perfume) }
    }

    override fun getItemCount() = perfumes.size

    fun updateData(newData: List<Perfume>) {
        perfumes = newData
        notifyDataSetChanged()
    }
}