package com.gaoshiqi.otakumap.detail.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.gaoshiqi.otakumap.databinding.FragmentPointsBinding
import com.gaoshiqi.otakumap.utils.BangumiUtils
import com.gaoshiqi.otakumap.detail.adapter.BangumiPointAdapter
import com.gaoshiqi.otakumap.detail.viewmodel.BangumiPointsState
import com.gaoshiqi.otakumap.detail.viewmodel.BangumiPointsViewModel
import com.gaoshiqi.map.MapActivity
import com.google.android.material.chip.Chip
import com.gaoshiqi.map.MapBottomSheetFragment
import com.gaoshiqi.map.data.LitePoint

/**
 * Created by gaoshiqi
 * on 2025/6/22 21:04
 * email: gaoshiqi@bilibili.com
 */
class PointsFragment: Fragment() {

    companion object {
        private const val ARG_SUBJECT_ID = "subject_id"

        fun newInstance(tabType: Int): PointsFragment {
            return PointsFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SUBJECT_ID, tabType)
                }
            }
        }
    }

    private val mSubjectId: Int by lazy {
        arguments?.getInt(ARG_SUBJECT_ID, 0)?: 0
    }
    private lateinit var mBinding: FragmentPointsBinding
    private val mAdapter: BangumiPointAdapter = BangumiPointAdapter() { point ->
        if (point.geo.size != 2) return@BangumiPointAdapter
        // 使用完整的 LitePoint 传递，支持收藏功能
        MapBottomSheetFragment.show(parentFragmentManager, point)
    }
    private val mViewModel: BangumiPointsViewModel by lazy {
        ViewModelProvider(requireActivity())[BangumiPointsViewModel::class.java]
    }
    private var pointList: List<LitePoint> ?= null
    private var renderedEpisodes: List<String>? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        renderedEpisodes = null
        mBinding = FragmentPointsBinding.inflate(inflater, container, false)
        return mBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mBinding.rvPoints.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = mAdapter
        }
        // 初始时隐藏集数选择器
        mBinding.episodeScrollView.visibility = View.GONE

        initObserver()
        mViewModel.loadPoints(mSubjectId)
    }

    private fun initObserver() {
        mViewModel.state.observe(viewLifecycleOwner) {state ->
            when (state) {
                is BangumiPointsState.LOADING -> {
                    showLoading()
                    mBinding.fabMap.hide()
                }
                is BangumiPointsState.SUCCESS -> {
                    if (state.data.isEmpty()) {
                        pointList = null
                        showEmpty()
                        mBinding.fabMap.hide()
                        mBinding.episodeScrollView.visibility = View.GONE
                        return@observe
                    }
                    hideLoading()
                    // 同一批点位可能因番剧信息晚到再发布一次，列表内容不变，滚动位置保持
                    mAdapter.updateList(state.data)
                    mBinding.fabMap.show()
                    mBinding.episodeScrollView.visibility = View.VISIBLE
                    pointList = mViewModel.getRawPoints()
                    updateEpisodeChips()
                }
                is BangumiPointsState.ERROR -> {
                    pointList = null
                    mBinding.fabMap.hide()
                    mBinding.episodeScrollView.visibility = View.GONE
                    mBinding.rvPoints.visibility = View.GONE
                    mBinding.loadingStateView.showError(state.error.text(requireContext())) {
                        mViewModel.loadPoints(mSubjectId)
                    }
                }
            }
        }

        mBinding.fabMap.setOnClickListener {
            val points = pointList
            if (points.isNullOrEmpty()) return@setOnClickListener
            MapActivity.start(requireContext(), points)
        }
    }

    private fun showLoading() {
        mBinding.loadingStateView.showLoading()
        mBinding.rvPoints.visibility = View.GONE
    }

    private fun showEmpty() {
        mBinding.loadingStateView.showEmpty()
        mBinding.rvPoints.visibility = View.GONE
    }

    private fun hideLoading() {
        mBinding.loadingStateView.hide()
        mBinding.rvPoints.visibility = View.VISIBLE
    }

    private fun updateEpisodeChips() {
        val episodes = mViewModel.getEpisodeList()
        if (episodes.isEmpty()) return
        // 番剧信息晚到时会再次发布同一批点位，集数未变就不重建 Chip，避免列表被滚回顶部
        if (episodes == renderedEpisodes) return
        renderedEpisodes = episodes

        mBinding.chipGroupEpisodes.removeAllViews()

        episodes.forEach { episode ->
            val chip = Chip(requireContext()).apply {
                text = BangumiUtils.episodeLabel(episode, context)
                isCheckable = true
                isClickable = true
                
                // 为每个chip设置tag来标识对应的episode
                tag = episode
            }
            mBinding.chipGroupEpisodes.addView(chip)
        }
        
        // 设置ChipGroup的选中监听器
        mBinding.chipGroupEpisodes.setOnCheckedStateChangeListener { group, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val checkedChip = group.findViewById<Chip>(checkedIds[0])
                val episode = checkedChip.tag as String
                scrollToEpisode(episode)
            }
        }
        
        // 设置第一个Chip为默认选中
        if (episodes.isNotEmpty()) {
            mBinding.chipGroupEpisodes.check(mBinding.chipGroupEpisodes.getChildAt(0).id)
        }
    }

    private fun scrollToEpisode(episode: String) {
        val position = mViewModel.getPositionForEpisode(episode)
        if (position != -1) {
            // 使用LinearLayoutManager将标题精确滑动到顶部
            (mBinding.rvPoints.layoutManager as? LinearLayoutManager)?.let { layoutManager ->
                layoutManager.scrollToPositionWithOffset(position, 0)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 如果有数据，显示 FAB
        if (!pointList.isNullOrEmpty()) {
            mBinding.fabMap.show()
        }
    }

    override fun onPause() {
        super.onPause()
        // 切换到其他 Tab 时隐藏 FAB
        mBinding.fabMap.hide()
    }

}