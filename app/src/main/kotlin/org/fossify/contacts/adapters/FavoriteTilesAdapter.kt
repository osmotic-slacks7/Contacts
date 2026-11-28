package org.fossify.contacts.adapters

import android.app.Activity
import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.signature.ObjectKey
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.databinding.ItemFavoriteTileBinding
import org.fossify.contacts.extensions.createOutlinedInitialAvatar
import org.fossify.contacts.extensions.getAvatarGradient
import android.graphics.drawable.GradientDrawable

/** Samsung One UI style favourites at the top of the contacts list: a 3 column grid of gradient tiles. */
class FavoriteTilesAdapter(
    private val activity: Activity,
    private val onClick: (Contact) -> Unit,
) : RecyclerView.Adapter<FavoriteTilesAdapter.TileHolder>() {

    var contacts: List<Contact> = emptyList()
        private set

    class TileHolder(val binding: ItemFavoriteTileBinding) : RecyclerView.ViewHolder(binding.root)

    fun updateItems(newItems: List<Contact>) {
        contacts = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount() = contacts.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        TileHolder(ItemFavoriteTileBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: TileHolder, position: Int) {
        val contact = contacts[position]
        val name = contact.getNameToDisplay()
        val hasPhoto = contact.photoUri.isNotEmpty() || contact.photo != null

        holder.binding.apply {
            var colors = getAvatarGradient(name)
            if (hasPhoto) {
                // a darker card behind photos, so the white name stays readable
                colors = intArrayOf(ColorUtils.blendARGB(colors[1], Color.BLACK, 0.35f), ColorUtils.blendARGB(colors[1], Color.BLACK, 0.65f))
            }
            favoriteTile.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
                cornerRadius = activity.resources.getDimension(R.dimen.favorite_tile_corner_radius)
            }
            favoriteTile.foreground = activity.getDrawable(org.fossify.commons.R.drawable.selector_clickable)
            favoriteTile.clipToOutline = true
            favoriteTileName.text = name
            favoriteTile.setOnClickListener { onClick(contact) }

            val placeholder = createOutlinedInitialAvatar(name).toDrawable(activity.resources)
            if (!hasPhoto) {
                Glide.with(activity).clear(favoriteTileImage)
                favoriteTileImage.setImageDrawable(placeholder)
            } else {
                val options = RequestOptions()
                    .signature(ObjectKey(contact.getSignatureKey()))
                    .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                    .error(placeholder)
                    .centerCrop()

                Glide.with(activity)
                    .load(contact.photoUri.ifEmpty { contact.photo })
                    .apply(options)
                    .apply(RequestOptions.circleCropTransform())
                    .into(favoriteTileImage)
            }
        }
    }

    override fun onViewRecycled(holder: TileHolder) {
        super.onViewRecycled(holder)
        if (!activity.isDestroyed && !activity.isFinishing) {
            Glide.with(activity).clear(holder.binding.favoriteTileImage as ImageView)
        }
    }
}
