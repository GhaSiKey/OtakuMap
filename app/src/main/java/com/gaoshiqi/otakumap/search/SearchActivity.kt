package com.gaoshiqi.otakumap.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.TextWatcher
import android.text.Editable
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.databinding.ActivitySearchBinding
import com.gaoshiqi.otakumap.databinding.LayoutSearchHistoryBinding
import com.gaoshiqi.otakumap.databinding.LayoutRecentViewsBinding
import com.gaoshiqi.otakumap.search.adapter.RecentViewAdapter
import com.gaoshiqi.otakumap.search.adapter.SearchResultAdapter
import com.gaoshiqi.otakumap.search.filter.ActiveFilterChip
import com.gaoshiqi.otakumap.search.filter.SearchFilterBottomSheet
import com.gaoshiqi.otakumap.search.filter.SearchFilterState
import com.gaoshiqi.otakumap.utils.KeyboardUtils
import com.gaoshiqi.otakumap.utils.centerContentWithin
import com.gaoshiqi.otakumap.widget.SearchHistoryTagGroupView
import com.gaoshiqi.otakumap.widget.TagGroupView
import com.gaoshiqi.otakumap.widget.hideRetry
import com.gaoshiqi.otakumap.widget.showRetry
import com.gaoshiqi.room.RecentViewEntity
import com.gaoshiqi.room.SearchHistoryEntity
import com.google.android.material.chip.Chip
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class SearchActivity : AppCompatActivity() {
    private lateinit var mBinding: ActivitySearchBinding
    private lateinit var mHistoryBinding: LayoutSearchHistoryBinding
    private lateinit var mRecentBinding: LayoutRecentViewsBinding
    private val mViewModel: SearchViewModel by viewModels()
    private val mAdapter = SearchResultAdapter()
    private val mRecentAdapter = RecentViewAdapter()
    private var isEditMode = false

    companion object {
        private const val EXTRA_META_TAG = "extra_tag"

        /** 详情页展示的是公共标签，不是筛选面板里手动输入的普通标签。 */
        fun startWithMetaTag(context: Context, tag: String) {
            context.startActivity(metaTagIntent(context, tag))
        }

        internal fun metaTagIntent(context: Context, tag: String): Intent =
            Intent(context, SearchActivity::class.java).putExtra(EXTRA_META_TAG, tag.trim())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        mBinding = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(mBinding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        initView()
        initObserver()
        setupBackPressHandler()
        setupFilterResult()
        if (savedInstanceState == null) handleTagIntent()
    }

    private fun initView() {
        if (mViewModel.state.value is SearchState.Idle && !intent.hasExtra(EXTRA_META_TAG)) {
            mBinding.searchBar.requestFocus()
        }
        mBinding.rvSearchResult.adapter = mAdapter
        mBinding.rvSearchResult.layoutManager = LinearLayoutManager(this)
        mBinding.rvSearchResult.centerContentWithin()

        setupSearchBar()
        setupHistoryView()
        setupRecentViewsView()
        setupFilterButton()

        mBinding.searchBar.postDelayed({
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                mBinding.searchBar.hasWindowFocus() && mBinding.searchBar.hasFocus() &&
                mViewModel.state.value is SearchState.Idle
            ) {
                KeyboardUtils.showSoftKeyboard(this, mBinding.searchBar)
            }
        }, 300)
    }

    private fun setupFilterButton() {
        mBinding.ivFilter.setOnClickListener {
            val manager = supportFragmentManager
            if (manager.isStateSaved || manager.findFragmentByTag(SearchFilterBottomSheet.TAG) != null) {
                return@setOnClickListener
            }
            KeyboardUtils.hideSoftKeyboard(this, mBinding.searchBar)
            val bottomSheet = SearchFilterBottomSheet.newInstance(mViewModel.filterState.value)
            bottomSheet.showNow(manager, SearchFilterBottomSheet.TAG)
        }
    }

    private fun setupFilterResult() {
        supportFragmentManager.setFragmentResultListener(
            SearchFilterBottomSheet.REQUEST_KEY,
            this
        ) { _, bundle ->
            val filters = BundleCompat.getParcelable(
                bundle, SearchFilterBottomSheet.RESULT_FILTER_STATE, SearchFilterState::class.java
            ) ?: return@setFragmentResultListener
            if (isEditMode) exitEditMode()
            mViewModel.handleIntent(SearchIntent.UpdateFilter(currentInput(), filters))
        }
    }

    /**
     * 处理从详情页标签点击跳转过来的场景：
     * 设置标签筛选条件并自动触发搜索
     */
    private fun handleTagIntent() {
        val tag = intent.getStringExtra(EXTRA_META_TAG)?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val filters = SearchFilterState.DEFAULT.copy(metaTags = listOf(tag))
        mViewModel.handleIntent(SearchIntent.UpdateFilter("", filters))
    }

    private fun setupHistoryView() {
        mHistoryBinding = LayoutSearchHistoryBinding.bind(mBinding.searchHistoryContainer.root)

        // 垃圾箱点击 -> 进入编辑模式
        mHistoryBinding.ivTrash.setOnClickListener {
            enterEditMode()
        }

        // Delete all 点击 -> 弹窗确认清空
        mHistoryBinding.tvDeleteAll.setOnClickListener {
            showClearHistoryDialog()
        }

        // Finish 点击 -> 退出编辑模式
        mHistoryBinding.tvFinish.setOnClickListener {
            exitEditMode()
        }

        // TagGroupView 回调
        mHistoryBinding.tagGroupHistory.setOnHistoryTagActionListener(
            object : SearchHistoryTagGroupView.OnHistoryTagActionListener {
                override fun onTagClick(keyword: String, position: Int) {
                    mBinding.searchBar.setText(keyword)
                    mBinding.searchBar.setSelection(keyword.length)
                    performSearch()
                }

                override fun onTagDelete(keyword: String, position: Int) {
                    mViewModel.handleIntent(SearchIntent.DeleteHistory(keyword))
                }
            }
        )
    }

    private fun setupRecentViewsView() {
        mRecentBinding = LayoutRecentViewsBinding.bind(mBinding.recentViewsContainer.root)
        mRecentBinding.rvRecentViews.adapter = mRecentAdapter
        mRecentBinding.rvRecentViews.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
    }

    private fun enterEditMode() {
        isEditMode = true
        updateEditModeUI()
        mHistoryBinding.tagGroupHistory.setEditMode(true)
    }

    private fun exitEditMode() {
        isEditMode = false
        updateEditModeUI()
        mHistoryBinding.tagGroupHistory.setEditMode(false)
        mHistoryBinding.tagGroupHistory.setExpanded(false)
    }

    private fun updateEditModeUI() {
        if (isEditMode) {
            mHistoryBinding.ivTrash.visibility = View.GONE
            mHistoryBinding.tvDeleteAll.visibility = View.VISIBLE
            mHistoryBinding.divider.visibility = View.VISIBLE
            mHistoryBinding.tvFinish.visibility = View.VISIBLE
        } else {
            mHistoryBinding.ivTrash.visibility = View.VISIBLE
            mHistoryBinding.tvDeleteAll.visibility = View.GONE
            mHistoryBinding.divider.visibility = View.GONE
            mHistoryBinding.tvFinish.visibility = View.GONE
        }
    }

    private fun setupBackPressHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isEditMode) {
                    exitEditMode()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun showClearHistoryDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.search_history_clear_confirm_title)
            .setMessage(R.string.search_history_clear_confirm_message)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                mViewModel.handleIntent(SearchIntent.ClearAllHistory)
                exitEditMode()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun updateHistoryView(history: List<SearchHistoryEntity>) {
        if (history.isEmpty()) {
            mBinding.searchHistoryContainer.root.visibility = View.GONE
            if (isEditMode) {
                exitEditMode()
            }
        } else {
            mBinding.searchHistoryContainer.root.visibility = View.VISIBLE
            val tags = history.map { TagGroupView.Tag(text = it.keyword) }
            mHistoryBinding.tagGroupHistory.setTags(tags)

            if (!isEditMode) {
                mHistoryBinding.tagGroupHistory.setExpanded(false)
            }
        }
    }

    private fun setupSearchBar() {
        mBinding.searchBar.setOnEditorActionListener { _, actionId, event ->
            when (actionId) {
                EditorInfo.IME_ACTION_SEARCH -> {
                    performSearch()
                    true
                }
                else -> {
                    if (event?.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_ENTER) {
                        performSearch()
                        true
                    } else {
                        false
                    }
                }
            }
        }

        mBinding.searchBar.addTextChangedListener(object : TextWatcher {
            private var hadQuery = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                hadQuery = !s.isNullOrBlank()
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim()
                if (hadQuery && query.isNullOrEmpty()) {
                    mViewModel.handleIntent(SearchIntent.ClearQuery)
                }
            }
        })
    }

    private fun currentInput(): String = mBinding.searchBar.text.toString().trim()

    private fun performSearch() {
        val query = currentInput()
        val hasFilter = mViewModel.filterState.value.hasActiveFilters()
        if (query.isNotEmpty() || hasFilter) {
            if (isEditMode) {
                exitEditMode()
            }
            mViewModel.handleIntent(SearchIntent.Search(query))
            mBinding.searchBar.clearFocus()
            KeyboardUtils.hideSoftKeyboard(this, mBinding.searchBar)
        } else {
            Toast.makeText(this, R.string.search_please_input, Toast.LENGTH_SHORT).show()
        }
    }

    private fun initObserver() {
        mBinding.rvSearchResult.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(
                recyclerView: RecyclerView,
                dx: Int,
                dy: Int
            ) {
                super.onScrolled(recyclerView, dx, dy)

                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                val lastVisibleItem = layoutManager.findLastVisibleItemPosition()
                val totalItemCount = layoutManager.itemCount
                val page = mViewModel.state.value as? SearchState.Success ?: return
                if (page.hasMore && totalItemCount > 0 && lastVisibleItem != RecyclerView.NO_POSITION &&
                    lastVisibleItem >= totalItemCount - 2
                ) {
                    // Never notify the adapter while RecyclerView is dispatching a scroll/layout.
                    recyclerView.post {
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && mViewModel.state.value === page) {
                            mViewModel.handleIntent(SearchIntent.LoadMore)
                        }
                    }
                }
            }
        })

        mBinding.tvSearch.setOnClickListener {
            performSearch()
        }

        mBinding.action.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        mViewModel.searchHistory.observe(this) { history ->
            updateHistoryView(history)
        }

        mViewModel.recentViews.observe(this) { recentViews ->
            updateRecentViewsVisibility(recentViews)
        }

        mViewModel.state.observe(this) { state ->
            mBinding.retryBar.hideRetry()
            mBinding.idleContentContainer.visibility = if (state is SearchState.Idle) View.VISIBLE else View.GONE
            when (state) {
                is SearchState.Error -> {
                    mBinding.rvSearchResult.visibility = View.GONE
                    mBinding.loadingStateView.showError(state.error.text(this)) {
                        mViewModel.handleIntent(SearchIntent.Retry)
                    }
                }
                SearchState.Idle -> {
                    mAdapter.setData(emptyList())
                    showEmpty()
                }
                is SearchState.LoadMore -> {
                    if (mAdapter.itemCount == 0) mAdapter.setData(state.data)
                    hideLoading()
                }
                is SearchState.LoadMoreError -> {
                    if (mAdapter.itemCount == 0) mAdapter.setData(state.data)
                    hideLoading()
                    mBinding.retryBar.showRetry(state.error) {
                        mViewModel.handleIntent(SearchIntent.Retry)
                    }
                }
                SearchState.Loading -> {
                    mAdapter.setData(emptyList())
                    showLoading()
                }
                is SearchState.Success -> {
                    mAdapter.setData(state.data)
                    if (state.data.isEmpty()) showNoResult() else hideLoading()
                }
            }
        }

        // 观察筛选状态 → 更新筛选图标
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mViewModel.filterState.collectLatest { filterState ->
                    updateFilterIcon(filterState.hasActiveFilters())
                }
            }
        }

        // 观察激活筛选标签
        mViewModel.activeFilterChips.observe(this) { chips ->
            updateActiveFilterChips(chips)
        }
    }

    private fun updateFilterIcon(hasActiveFilters: Boolean) {
        val iconRes = if (hasActiveFilters) R.drawable.ic_filter_active else R.drawable.ic_filter
        mBinding.ivFilter.setImageResource(iconRes)
    }

    private fun updateActiveFilterChips(chips: List<ActiveFilterChip>) {
        val chipGroup = mBinding.chipGroupActiveFilters
        chipGroup.removeAllViews()

        if (chips.isEmpty()) {
            mBinding.filterChipsScroll.visibility = View.GONE
            return
        }

        mBinding.filterChipsScroll.visibility = View.VISIBLE
        chips.forEach { filterChip ->
            val chip = Chip(this).apply {
                text = when {
                    filterChip.labelResId == 0 -> filterChip.displayText
                    filterChip.displayText.isBlank() -> getString(filterChip.labelResId)
                    else -> getString(
                        R.string.filter_value_format, getString(filterChip.labelResId), filterChip.displayText
                    )
                }
                isCloseIconVisible = true
                setOnCloseIconClickListener {
                    mViewModel.handleIntent(SearchIntent.RemoveFilterChip(currentInput(), filterChip))
                }
                textSize = 12f
            }
            chipGroup.addView(chip)
        }
    }

    private fun updateRecentViewsVisibility(recentViews: List<RecentViewEntity>) {
        if (recentViews.isEmpty()) {
            mBinding.recentViewsContainer.root.visibility = View.GONE
        } else {
            mBinding.recentViewsContainer.root.visibility = View.VISIBLE
            mRecentAdapter.setData(recentViews)
        }
    }

    private fun showLoading() {
        mBinding.loadingStateView.showLoading()
        mBinding.rvSearchResult.visibility = View.GONE
    }

    private fun showEmpty() {
        mBinding.loadingStateView.showEmpty(message = getString(R.string.search_hint))
        mBinding.rvSearchResult.visibility = View.GONE
    }

    private fun showNoResult() {
        mBinding.loadingStateView.showEmpty(message = getString(R.string.search_no_result))
        mBinding.rvSearchResult.visibility = View.GONE
    }

    private fun hideLoading() {
        mBinding.loadingStateView.hide()
        mBinding.rvSearchResult.visibility = View.VISIBLE
    }
}
