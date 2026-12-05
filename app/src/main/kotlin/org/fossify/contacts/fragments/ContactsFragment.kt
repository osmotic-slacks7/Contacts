package org.fossify.contacts.fragments

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.ContactsContract
import android.util.AttributeSet
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import androidx.recyclerview.widget.GridLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.google.android.material.appbar.AppBarLayout
import com.reddit.indicatorfastscroll.FastScrollItemIndicator
import com.reddit.indicatorfastscroll.FastScrollerView
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.isVisible
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.toast
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.helpers.TAB_GROUPS
import org.fossify.commons.models.RadioItem
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.extensions.areSystemAnimationsEnabled
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.activities.EditContactActivity
import org.fossify.contacts.activities.InsertOrEditContactActivity
import org.fossify.contacts.activities.MainActivity
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.adapters.ContactsAdapter
import org.fossify.contacts.adapters.FavoriteTilesAdapter
import org.fossify.contacts.extensions.ToneRole
import org.fossify.contacts.extensions.createInitialsAvatar
import org.fossify.contacts.extensions.getToneColor
import org.fossify.contacts.databinding.FragmentContactsBinding
import org.fossify.contacts.databinding.FragmentLettersLayoutBinding
import org.fossify.contacts.extensions.config
import org.fossify.contacts.extensions.viewContact
import org.fossify.contacts.helpers.LOCATION_CONTACTS_TAB
import org.fossify.contacts.interfaces.RefreshContactsListener

class ContactsFragment(context: Context, attributeSet: AttributeSet) : MyViewPagerFragment<MyViewPagerFragment.LetterLayout>(context, attributeSet) {

    private lateinit var binding: FragmentContactsBinding

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentContactsBinding.bind(this)
        innerBinding = LetterLayout(FragmentLettersLayoutBinding.bind(binding.root))
    }

    override fun fabClicked() {
        activity?.hideKeyboard()
        Intent(context, EditContactActivity::class.java).apply {
            context.startActivity(this)
        }
    }

    override fun placeholderClicked() {
        if (activity is MainActivity) {
            (activity as MainActivity).showFilterDialog()
        } else if (activity is InsertOrEditContactActivity) {
            (activity as InsertOrEditContactActivity).showFilterDialog()
        }
    }

    fun setupContactsAdapter(contacts: List<Contact>) {
        setupViewVisibility(contacts.isNotEmpty())
        setupOneUiHeader(contacts)
        val currAdapter = innerBinding.fragmentList.adapter

        if (currAdapter == null || forceListRedraw) {
            forceListRedraw = false
            val location = LOCATION_CONTACTS_TAB

            ContactsAdapter(
                activity = activity as SimpleActivity,
                contactItems = contacts.toMutableList(),
                refreshListener = activity as RefreshContactsListener,
                location = location,
                removeListener = null,
                recyclerView = innerBinding.fragmentList,
                enableDrag = false,
                itemClick = {
                    (activity as RefreshContactsListener).contactClicked(it as Contact)
                },
                profileIconClick = {
                    activity?.viewContact(it as Contact)
                }
            ).apply {
                innerBinding.fragmentList.adapter = this
            }

            if (context.areSystemAnimationsEnabled) {
                innerBinding.fragmentList.scheduleLayoutAnimation()
            }
        } else {
            (currAdapter as ContactsAdapter).apply {
                startNameWithSurname = context.config.startNameWithSurname
                showPhoneNumbers = context.config.showPhoneNumbers
                showContactThumbnails = context.config.showContactThumbnails
                updateItems(contacts)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Samsung One UI style top of the list: Favourites tiles, My profile and Groups
    // ---------------------------------------------------------------------------------------------

    private var headerEnabled = false
    private var headerHiddenForSearch = false
    private var favoritesAdapter: FavoriteTilesAdapter? = null
    private var profileName = ""
    private var profilePhotoUri = ""
    private var headerContacts: List<Contact> = emptyList()

    private fun setupOneUiHeader(contacts: List<Contact>) {
        val mainActivity = activity as? MainActivity ?: return
        if (!headerEnabled) {
            headerEnabled = true
            initOneUiHeader(mainActivity)
        }

        headerContacts = contacts
        val favorites = contacts.filter { it.starred == 1 }
        favoritesAdapter?.updateItems(favorites)
        binding.contactsHeaderFavoritesTitle.beVisibleIf(favorites.isNotEmpty())
        binding.contactsHeaderFavorites.beVisibleIf(favorites.isNotEmpty())
        binding.contactsHeaderGroups.beVisibleIf(context.config.showTabs and TAB_GROUPS != 0)
        loadProfile()
        updateHeaderVisibility()
    }

    private fun initOneUiHeader(mainActivity: MainActivity) {
        // the list sits below the header and pushes it up while scrolling, like one long page
        (innerBinding.fragmentWrapper.layoutParams as CoordinatorLayout.LayoutParams).behavior = AppBarLayout.ScrollingViewBehavior()
        innerBinding.fragmentWrapper.requestLayout()

        binding.contactsHeaderFavorites.layoutManager = GridLayoutManager(context, 3)
        favoritesAdapter = FavoriteTilesAdapter(mainActivity) { contact ->
            (activity as? RefreshContactsListener)?.contactClicked(contact)
        }
        binding.contactsHeaderFavorites.adapter = favoritesAdapter

        binding.contactsHeaderProfile.setOnClickListener { openProfile() }
        binding.contactsHeaderProfile.setOnLongClickListener {
            pickProfileContact()
            true
        }
        binding.contactsHeaderGroups.setOnClickListener { mainActivity.openGroupsTab() }

        // jumping to a letter collapses the header, so the letter lands at the top
        innerBinding.letterFastscroller.itemIndicatorSelectedCallbacks += object : FastScrollerView.ItemIndicatorSelectedCallback {
            override fun onItemIndicatorSelected(indicator: FastScrollItemIndicator, indicatorCenterY: Int, itemPosition: Int, moveInstantly: Boolean) {
                binding.contactsHeaderAppbar.setExpanded(false, false)
            }
        }

        updateOneUiHeaderColors()
    }

    fun updateOneUiHeaderColors() {
        if (!headerEnabled) return
        val textColor = context.getProperTextColor()
        val cardColor = context.getToneColor(ToneRole.CARD)
        val radius = resources.getDimension(R.dimen.list_card_corner_radius)
        val selector = org.fossify.commons.R.drawable.selector_clickable

        listOf(binding.contactsHeaderFavoritesLabel, binding.contactsHeaderProfileLabel).forEach {
            it.setTextColor(textColor.adjustAlpha(0.6f))
        }
        binding.contactsHeaderFavoritesStar.applyColorFilter(textColor.adjustAlpha(0.6f))
        binding.contactsHeaderProfileName.setTextColor(textColor)
        binding.contactsHeaderGroupsLabel.setTextColor(textColor)

        listOf(binding.contactsHeaderProfile, binding.contactsHeaderGroups).forEach {
            it.background = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = radius
            }
            it.foreground = context.getDrawable(selector)
            it.clipToOutline = true
        }

        binding.contactsHeaderGroupsIcon.apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.blendARGB(cardColor, textColor, 0.28f))
            }
            applyColorFilter(cardColor)
        }
    }

    /** Hides the header while searching, the results then start at the top. */
    fun setOneUiHeaderHiddenForSearch(hidden: Boolean) {
        headerHiddenForSearch = hidden
        updateHeaderVisibility()
    }

    private fun updateHeaderVisibility() {
        if (!headerEnabled) return
        binding.contactsHeaderAppbar.beVisible()
        // the bar itself stays, so the list keeps its scrolling link to it; only its content hides while searching
        val show = !headerHiddenForSearch
        if (binding.contactsHeader.isVisible() != show) {
            binding.contactsHeader.beVisibleIf(show)
            binding.contactsHeaderAppbar.setExpanded(true, false)
            innerBinding.fragmentWrapper.requestLayout()
        }
    }

    /** The phone owner's own card ("Me" profile), shown as "My profile" like on Samsung phones. */
    private fun loadProfile() {
        val appContext = context.applicationContext
        ensureBackgroundThread {
            var name = ""
            var photo = ""
            try {
                val projection = arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
                appContext.contentResolver.query(ContactsContract.Profile.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        name = cursor.getString(0) ?: ""
                        photo = cursor.getString(1) ?: ""
                    }
                }
            } catch (ignored: Exception) {
            }

            activity?.runOnUiThread {
                profileName = name
                profilePhotoUri = photo
                showProfile()
            }
        }
    }

    private val oneUiPrefs by lazy { context.getSharedPreferences("one_ui_style", Context.MODE_PRIVATE) }

    /** The contact chosen in the app as "My profile", for phones that don't share their own profile card. */
    private fun getChosenProfileContact(): Contact? {
        val id = oneUiPrefs.getInt(PROFILE_CONTACT_ID, -1)
        return if (id == -1) null else headerContacts.firstOrNull { it.id == id }
    }

    private fun showProfile() {
        if (activity?.isDestroyed != false) return
        binding.contactsHeaderProfileLabel.beVisible()
        binding.contactsHeaderProfile.beVisible()

        val image = binding.contactsHeaderProfileImage
        Glide.with(activity!!).clear(image)
        image.background = null
        image.setPadding(0, 0, 0, 0)
        image.clearColorFilter()
        binding.contactsHeaderProfileName.alpha = 1f

        val chosen = getChosenProfileContact()
        val name: String
        val photo: Any?
        when {
            chosen != null -> {
                name = chosen.getNameToDisplay()
                photo = chosen.photoUri.ifEmpty { chosen.photo }
            }

            profileName.isNotBlank() -> {
                name = profileName
                photo = profilePhotoUri.ifEmpty { null }?.let { Uri.parse(it) }
            }

            else -> {
                // nothing to show yet: offer to pick one's own contact
                binding.contactsHeaderProfileName.text = context.getString(R.string.one_ui_set_up_profile)
                binding.contactsHeaderProfileName.alpha = 0.7f
                val cardColor = context.getToneColor(ToneRole.CARD)
                image.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ColorUtils.blendARGB(cardColor, context.getProperTextColor(), 0.28f))
                }
                val padding = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.normal_margin)
                image.setPadding(padding, padding, padding, padding)
                image.setImageResource(org.fossify.commons.R.drawable.ic_person_vector)
                image.applyColorFilter(cardColor)
                return
            }
        }

        binding.contactsHeaderProfileName.text = name
        val placeholder = createInitialsAvatar(name).toDrawable(resources)
        if (photo == null) {
            image.setImageDrawable(placeholder)
        } else {
            Glide.with(activity!!)
                .load(photo)
                .apply(RequestOptions().error(placeholder).centerCrop())
                .apply(RequestOptions.circleCropTransform())
                .into(image)
        }
    }

    /** Lets the user pick their own contact as "My profile". Also reachable later by pressing and holding the row. */
    private fun pickProfileContact() {
        val currentActivity = activity ?: return
        val items = headerContacts
            .sortedBy { it.getNameToDisplay().lowercase() }
            .map { RadioItem(it.id, it.getNameToDisplay()) } as ArrayList<RadioItem>
        if (items.isEmpty()) return

        RadioGroupDialog(currentActivity, items, oneUiPrefs.getInt(PROFILE_CONTACT_ID, -1), R.string.one_ui_choose_profile) { id ->
            oneUiPrefs.edit().putInt(PROFILE_CONTACT_ID, id as Int).apply()
            showProfile()
        }
    }

    /** A chosen contact opens in this app. The phone's own profile card opens in the phone's contacts app, since Fossify can't show it. */
    private fun openProfile() {
        val chosen = getChosenProfileContact()
        if (chosen != null) {
            activity?.viewContact(chosen)
            return
        } else if (profileName.isBlank()) {
            pickProfileContact()
            return
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(ContactsContract.Profile.CONTENT_URI, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
        }
        val target = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { !it.activityInfo.packageName.startsWith("org.fossify.contacts") }

        if (target == null) {
            context.toast(R.string.one_ui_no_profile_app)
            return
        }

        intent.setClassName(target.activityInfo.packageName, target.activityInfo.name)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            context.toast(R.string.one_ui_no_profile_app)
        }
    }

    companion object {
        private const val PROFILE_CONTACT_ID = "profile_contact_id"
    }
}
