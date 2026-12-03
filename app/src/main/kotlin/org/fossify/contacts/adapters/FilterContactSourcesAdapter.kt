package org.fossify.contacts.adapters

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.helpers.SMT_PRIVATE
import org.fossify.commons.models.contacts.ContactSource
import org.fossify.contacts.R
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.databinding.ItemFilterContactSourceBinding
import org.fossify.contacts.extensions.getFriendlySourceName
import org.fossify.contacts.extensions.getSourceDetail
import org.fossify.contacts.extensions.getSourceIcon
import org.fossify.contacts.extensions.groupContactSources

/**
 * Samsung One UI style "Contacts to display": one row per account with its app icon and a friendly name.
 * Android can list one address under several account types; those share a row, since contacts only remember the address.
 */
class FilterContactSourcesAdapter(
    val activity: SimpleActivity,
    contactSources: List<ContactSource>,
    private val displayContactSources: List<String>
) : RecyclerView.Adapter<FilterContactSourcesAdapter.ViewHolder>() {

    private val groups = groupContactSources(contactSources)
    private val selectedGroups = HashSet<Int>()

    init {
        groups.forEachIndexed { index, group ->
            val source = group.first()
            val isShown = if (source.type == SMT_PRIVATE) displayContactSources.contains(SMT_PRIVATE) else displayContactSources.contains(source.name)
            if (isShown) {
                selectedGroups.add(index)
            }
        }
    }

    fun getSelectedContactSources() = groups.filterIndexed { index, _ -> selectedGroups.contains(index) }.flatten()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemFilterContactSourceBinding.inflate(activity.layoutInflater, parent, false).root)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bindView(groups[position], position)
    }

    override fun getItemCount() = groups.size

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        fun bindView(group: List<ContactSource>, position: Int): View {
            val source = group.first()
            val isSelected = selectedGroups.contains(position)
            val textColor = activity.getProperTextColor()
            ItemFilterContactSourceBinding.bind(itemView).apply {
                filterContactSourceCheckbox.setColors(textColor, activity.getProperPrimaryColor(), activity.getProperBackgroundColor())
                filterContactSourceCheckbox.isChecked = isSelected

                filterContactSourceTitle.text = activity.getFriendlySourceName(source)
                filterContactSourceTitle.setTextColor(textColor)

                val count = group.maxOf { it.count }
                val countText = if (count >= 0) activity.resources.getQuantityString(R.plurals.one_ui_contact_count, count, count) else ""
                val detail = listOf(getSourceDetail(source), countText).filter { it.isNotEmpty() }.joinToString(" · ")
                filterContactSourceDetail.text = detail
                filterContactSourceDetail.setTextColor(textColor)
                filterContactSourceDetail.beVisibleIf(detail.isNotEmpty())

                val icon = group.firstNotNullOfOrNull { activity.getSourceIcon(it) }
                if (icon != null) {
                    filterContactSourceIcon.setImageDrawable(icon)
                    filterContactSourceIcon.clearColorFilter()
                } else {
                    val fallback = when {
                        source.type.startsWith("vnd.sec.contact.sim") -> org.fossify.commons.R.drawable.ic_sim_vector
                        source.type == "vnd.sec.contact.phone" || source.name.isEmpty() -> org.fossify.commons.R.drawable.ic_phone_vector
                        else -> org.fossify.commons.R.drawable.ic_person_vector
                    }
                    filterContactSourceIcon.setImageResource(fallback)
                    filterContactSourceIcon.applyColorFilter(textColor)
                }

                filterContactSourceHolder.setOnClickListener {
                    if (selectedGroups.contains(position)) selectedGroups.remove(position) else selectedGroups.add(position)
                    notifyItemChanged(position)
                }
            }

            return itemView
        }
    }
}
