package com.example.refocus

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

/**
 * RecyclerView adapter for displaying the list of launchable apps.
 */
class AppListAdapter(
    private val apps: List<AppInfo>,
    private var selectedPackage: String?,
    private val onAppSelected: (String) -> Unit
) : RecyclerView.Adapter<AppListAdapter.AppViewHolder>() {

    class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cardView: MaterialCardView = itemView.findViewById(R.id.appCard)
        val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        val nameView: TextView = itemView.findViewById(R.id.appName)
        val selectedIndicator: ImageView = itemView.findViewById(R.id.selectedIndicator)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        val isSelected = app.packageName == selectedPackage

        holder.iconView.setImageDrawable(app.icon)
        holder.nameView.text = app.appName
        
        // Show/hide selection indicator
        holder.selectedIndicator.visibility = if (isSelected) View.VISIBLE else View.GONE
        
        // Visual feedback for selected item
        holder.cardView.isChecked = isSelected
        holder.cardView.strokeWidth = if (isSelected) 4 else 0

        holder.cardView.setOnClickListener {
            val previousSelected = selectedPackage
            selectedPackage = app.packageName
            onAppSelected(app.packageName)
            
            // Update previous and current selection
            if (previousSelected != null) {
                val previousIndex = apps.indexOfFirst { it.packageName == previousSelected }
                if (previousIndex != -1) {
                    notifyItemChanged(previousIndex)
                }
            }
            notifyItemChanged(position)
        }
    }

    override fun getItemCount(): Int = apps.size

    fun updateSelectedPackage(packageName: String?) {
        val previousSelected = selectedPackage
        selectedPackage = packageName
        
        if (previousSelected != null) {
            val previousIndex = apps.indexOfFirst { it.packageName == previousSelected }
            if (previousIndex != -1) {
                notifyItemChanged(previousIndex)
            }
        }
        
        if (packageName != null) {
            val newIndex = apps.indexOfFirst { it.packageName == packageName }
            if (newIndex != -1) {
                notifyItemChanged(newIndex)
            }
        }
    }
}
