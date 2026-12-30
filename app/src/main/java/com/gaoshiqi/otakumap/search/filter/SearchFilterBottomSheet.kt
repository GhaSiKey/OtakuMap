package com.gaoshiqi.otakumap.search.filter

import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.os.BundleCompat
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.setFragmentResult
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.databinding.FragmentSearchFilterBinding
import com.gaoshiqi.otakumap.databinding.ItemRangeInputBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.TextInputLayout

/** 面板内的草稿独立于已应用筛选。只有点应用且全部字段有效时才返回结果。 */
class SearchFilterBottomSheet : BottomSheetDialogFragment() {

    private var _binding: FragmentSearchFilterBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSearchFilterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 三个 include 复用 et_min/et_max，动态 Chip 的 ID 也不稳定。整个表单用一份显式草稿恢复，
        // 避免框架按 View ID 二次覆盖；滚动位置仍由外层 NestedScrollView 自行恢复。
        binding.filterFields.isSaveFromParentEnabled = false
        setupChoices()
        setupTagInput()
        setupDatePickers()
        setupRanges()
        binding.btnReset.setOnClickListener { restoreState(SearchFilterState.DEFAULT) }
        binding.tvResetTop.setOnClickListener { restoreState(SearchFilterState.DEFAULT) }
        binding.btnApply.setOnClickListener { applyFilter() }

        val draft = savedInstanceState?.let { BundleCompat.getParcelable(it, KEY_DRAFT, SearchFilterState::class.java) }
        val initial = arguments?.let { BundleCompat.getParcelable(it, ARG_FILTER_STATE, SearchFilterState::class.java) }
        restoreState(draft ?: initial?.normalized() ?: SearchFilterState.DEFAULT, savedInstanceState?.getString(KEY_TAG_INPUT).orEmpty())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (_binding == null) return
        // 不验证、不 trim、不将待输入的标签合并到 Chip；无效输入也应允许在重建后继续编辑。
        outState.putParcelable(KEY_DRAFT, collectDraft())
        outState.putString(KEY_TAG_INPUT, binding.etTag.text.toString())
    }

    override fun onStart() {
        super.onStart()
        val bottomSheet = requireView().parent as View
        // 横屏窗口可用高度小，固定 60% 会只剩 200dp；改为按屏幕短边比例，并给内容设下限。
        // 大屏上限制弹窗宽度，避免一行筛选条件横跨整屏。
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val heightRatio = if (isLandscape) 0.92f else 0.6f
        val desiredHeight = (resources.displayMetrics.heightPixels * heightRatio).toInt()
        bottomSheet.layoutParams = bottomSheet.layoutParams.apply { width = dialogWidth() }
        bottomSheet.layoutParams.height = desiredHeight

        val behavior = BottomSheetBehavior.from(bottomSheet)
        behavior.peekHeight = desiredHeight
        behavior.maxHeight = desiredHeight
        behavior.isFitToContents = true
        // The handle is a non-clickable child: let BottomSheetBehavior intercept drags itself.
        behavior.isDraggable = true
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
    }

    /** 大屏上把弹窗宽度限制在 640dp，并居中显示 */
    private fun dialogWidth(): Int {
        val width = resources.displayMetrics.widthPixels
        val max = (640 * resources.displayMetrics.density).toInt()
        return if (width > max) max else width
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupChoices() = with(binding) {
        SortOption.entries.forEach { chipGroupSort.addChoice(it, it.labelResId) }
        SubjectType.entries.forEach { chipGroupType.addChoice(it, it.labelResId) }
        NsfwOption.entries.forEach { chipGroupNsfw.addChoice(it, it.labelResId) }
        chipGroupType.setOnCheckedStateChangeListener { _, checkedIds ->
            tvAllTypes.isVisible = checkedIds.isEmpty()
        }
    }

    private fun ChipGroup.addChoice(option: Any, label: Int) {
        addView(Chip(context).apply {
            text = getString(label)
            tag = option
            isCheckable = true
            checkedIcon = null
            chipBackgroundColor = resources.getColorStateList(R.color.chip_bg_color, null)
            setTextColor(resources.getColorStateList(R.color.chip_text_color, null))
            chipStrokeColor = resources.getColorStateList(R.color.chip_stroke_color, null)
            chipStrokeWidth = resources.getDimension(R.dimen.chip_stroke_width)
        })
    }

    private val ChipGroup.chips get() = children.filterIsInstance<Chip>()

    private fun setupRanges() = with(binding) {
        rangeRating.setup(R.string.filter_rating_min, R.string.filter_rating_max, decimal = true)
        rangeRatingCount.setup(R.string.filter_rating_count_min, R.string.filter_rating_count_max)
        rangeRank.setup(R.string.filter_rank_min, R.string.filter_rank_max)
    }

    private fun ItemRangeInputBinding.setup(minLabel: Int, maxLabel: Int, decimal: Boolean = false) {
        tilMin.hint = getString(minLabel)
        tilMax.hint = getString(maxLabel)
        // 仅选择键盘，不装会把粘贴的 -1/1.5 静默变成 1/15 的 DigitsKeyListener。
        val keyboard = if (decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        else InputType.TYPE_CLASS_NUMBER
        listOf(etMin, etMax).forEach { field ->
            field.setRawInputType(keyboard)
            field.doAfterTextChanged { clearRangeErrors(tilMin, tilMax) }
        }
    }

    private fun restoreState(state: SearchFilterState, tagInput: String = "") = with(binding) {
        chipGroupSort.chips.first { it.tag == state.sort }.isChecked = true
        chipGroupType.chips.forEach { it.isChecked = (it.tag as SubjectType) in state.types }
        tvAllTypes.isVisible = state.types.isEmpty()
        chipGroupNsfw.chips.first { it.tag == state.nsfw }.isChecked = true

        etTag.setText(tagInput)
        chipGroupTags.removeAllViews()
        state.metaTags.forEach { addTagChip(it, ChipType.META_TAG) }
        state.tags.forEach { addTagChip(it, ChipType.TAG) }
        etDateStart.setText(state.airDateStart)
        etDateEnd.setText(state.airDateEnd)
        rangeRating.restore(state.rating)
        rangeRatingCount.restore(state.ratingCount)
        rangeRank.restore(state.rank)
    }

    private fun ItemRangeInputBinding.restore(range: RangeCondition) {
        etMin.setText(range.min)
        etMax.setText(range.max)
    }

    private fun ItemRangeInputBinding.readRange() = RangeCondition(etMin.text.toString(), etMax.text.toString())

    private fun collectDraft(): SearchFilterState = with(binding) {
        val tagChips = chipGroupTags.chips.map { it.tag as ActiveFilterChip }.toList()
        SearchFilterState(
            sort = chipGroupSort.chips.firstOrNull { it.isChecked }?.tag as? SortOption ?: SortOption.MATCH,
            types = chipGroupType.chips.filter { it.isChecked }.map { it.tag as SubjectType }.toSet(),
            tags = tagChips.filter { it.type == ChipType.TAG }.map { it.tagValue },
            metaTags = tagChips.filter { it.type == ChipType.META_TAG }.map { it.tagValue },
            airDateStart = etDateStart.text.toString(),
            airDateEnd = etDateEnd.text.toString(),
            rating = rangeRating.readRange(),
            ratingCount = rangeRatingCount.readRange(),
            rank = rangeRank.readRange(),
            nsfw = chipGroupNsfw.chips.firstOrNull { it.isChecked }?.tag as? NsfwOption ?: NsfwOption.NO_FILTER
        )
    }

    private fun setupTagInput() = with(binding) {
        btnAddTag.setOnClickListener { addTag() }
        etTag.doAfterTextChanged { tilTag.error = null }
        etTag.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false
            addTag()
            true
        }
    }

    private fun addTag() {
        val tag = binding.etTag.text.toString().trim()
        if (tag.isEmpty()) {
            binding.etTag.text?.clear()
            return
        }
        val issue = collectDraft().tagIssue(tag)
        if (issue == null) addTagChip(tag, ChipType.TAG)
        if (showTagIssue(issue)) binding.etTag.text?.clear()
    }

    /** 重复输入按已有标签处理；超长或超额必须先让用户修正，不能静默截断。 */
    private fun showTagIssue(issue: TagIssue?): Boolean {
        val message = when (issue) {
            TagIssue.DUPLICATE -> {
                Toast.makeText(requireContext(), R.string.filter_tag_duplicate, Toast.LENGTH_SHORT).show()
                return true
            }
            TagIssue.TOO_MANY -> resources.getQuantityString(R.plurals.filter_tag_limit, MAX_USER_TAGS, MAX_USER_TAGS)
            TagIssue.TOO_LONG -> resources.getQuantityString(R.plurals.filter_tag_too_long, MAX_TAG_LENGTH, MAX_TAG_LENGTH)
            null -> return true
        }
        binding.tilTag.error = message
        binding.etTag.requestFocus()
        return false
    }

    private fun addTagChip(value: String, type: ChipType) {
        binding.chipGroupTags.addView(Chip(requireContext()).apply {
            tag = ActiveFilterChip(type, tagValue = value)
            text = if (type == ChipType.META_TAG) {
                getString(R.string.filter_value_format, getString(R.string.filter_meta_tag), value)
            } else value
            isCloseIconVisible = true
            setOnCloseIconClickListener {
                binding.chipGroupTags.removeView(this)
                binding.tilTag.error = null
            }
        })
    }

    private fun setupDatePickers() {
        for (key in listOf(DATE_START, DATE_END)) {
            val field = if (key == DATE_START) binding.etDateStart else binding.etDateEnd
            field.keyListener = null
            field.isFocusable = true
            field.showSoftInputOnFocus = false
            field.setOnClickListener { showDatePicker(key) }
            field.setOnLongClickListener { field.text?.clear(); true }
            field.doAfterTextChanged { clearRangeErrors(binding.tilDateStart, binding.tilDateEnd) }
            // 子 Fragment 会被框架恢复，但构建时注册的监听器不会。
            @Suppress("UNCHECKED_CAST")
            val restored = childFragmentManager.findFragmentByTag(key) as? MaterialDatePicker<Long>
            restored?.bindSelection(key)
        }
    }

    private fun showDatePicker(key: String) {
        if (childFragmentManager.isStateSaved || childFragmentManager.findFragmentByTag(key) != null) return
        val field = if (key == DATE_START) binding.etDateStart else binding.etDateEnd
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(if (key == DATE_START) R.string.filter_date_start else R.string.filter_date_end)
            .apply { parseFilterDate(field.text.toString())?.let { setSelection(it.time) } }
            .build()
        picker.bindSelection(key)
        picker.showNow(childFragmentManager, key)
    }

    private fun MaterialDatePicker<Long>.bindSelection(key: String) {
        clearOnPositiveButtonClickListeners()
        addOnPositiveButtonClickListener { timestamp ->
            val form = _binding ?: return@addOnPositiveButtonClickListener
            val field = if (key == DATE_START) form.etDateStart else form.etDateEnd
            field.setText(formatFilterDate(timestamp))
        }
    }

    private fun clearRangeErrors(start: TextInputLayout, end: TextInputLayout) {
        start.error = null
        end.error = null
    }

    private fun showRangeIssue(
        start: TextInputLayout,
        end: TextInputLayout,
        issue: RangeIssue?,
        invalid: Int,
        reversed: Int = R.string.filter_range_reversed
    ): TextInputLayout? {
        clearRangeErrors(start, end)
        if (issue == null) return null
        val target = if (issue == RangeIssue.INVALID_MIN) start else end
        target.error = getString(if (issue == RangeIssue.REVERSED) reversed else invalid)
        return target
    }

    private fun applyFilter() = with(binding) {
        val state = collectDraft().normalized()
        val pendingTag = etTag.text.toString().trim()
        val tagIssue = state.tagIssue(pendingTag)
        if (!showTagIssue(tagIssue)) return@with
        val date = RangeCondition(state.airDateStart, state.airDateEnd)
        val firstError = listOfNotNull(
            showRangeIssue(tilDateStart, tilDateEnd, date.dateIssue(), R.string.filter_date_invalid, R.string.filter_date_reversed),
            showRangeIssue(rangeRating.tilMin, rangeRating.tilMax, state.rating.ratingIssue(), R.string.filter_rating_invalid),
            showRangeIssue(rangeRatingCount.tilMin, rangeRatingCount.tilMax, state.ratingCount.countIssue(), R.string.filter_rating_count_invalid),
            showRangeIssue(rangeRank.tilMin, rangeRank.tilMax, state.rank.rankIssue(), R.string.filter_rank_invalid)
        ).firstOrNull()
        if (firstError != null) {
            firstError.editText?.requestFocus()
            firstError.post {
                firstError.requestRectangleOnScreen(Rect(0, 0, firstError.width, firstError.height), true)
            }
            return@with
        }
        val result = if (pendingTag.isNotEmpty() && tagIssue == null) state.copy(tags = state.tags + pendingTag) else state
        setFragmentResult(REQUEST_KEY, bundleOf(RESULT_FILTER_STATE to result))
        dismiss()
    }

    companion object {
        const val TAG = "SearchFilterBottomSheet"
        const val REQUEST_KEY = "search_filter_result"
        const val RESULT_FILTER_STATE = "filter_state"
        private const val ARG_FILTER_STATE = "arg_filter_state"
        private const val KEY_DRAFT = "filter_draft"
        private const val KEY_TAG_INPUT = "filter_tag_input"
        private const val DATE_START = "date_picker_start"
        private const val DATE_END = "date_picker_end"

        fun newInstance(currentState: SearchFilterState): SearchFilterBottomSheet {
            return SearchFilterBottomSheet().apply {
                arguments = bundleOf(ARG_FILTER_STATE to currentState)
            }
        }
    }
}
