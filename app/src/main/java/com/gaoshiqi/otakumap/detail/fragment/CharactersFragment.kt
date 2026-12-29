package com.gaoshiqi.otakumap.detail.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.gaoshiqi.otakumap.databinding.FragmentCharactersBinding
import com.gaoshiqi.otakumap.detail.adapter.BangumiCharacterAdapter
import com.gaoshiqi.otakumap.detail.viewmodel.BangumiCharacterState
import com.gaoshiqi.otakumap.detail.viewmodel.BangumiCharactersViewModel

/**
 * Created by gaoshiqi
 * on 2025/6/9 17:59
 * email: gaoshiqi@bilibili.com
 */
class CharactersFragment: Fragment() {

    companion object {

        private const val ARG_SUBJECT_ID = "subject_id"

        fun newInstance(tabType: Int): CharactersFragment {
            return CharactersFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SUBJECT_ID, tabType)
                }
            }
        }
    }

    private val mSubjectId: Int by lazy {
        arguments?.getInt(ARG_SUBJECT_ID, 0) ?: 0
    }
    private lateinit var mBinding: FragmentCharactersBinding
    private val mAdapter: BangumiCharacterAdapter by lazy {
        // 手机竖屏 3 列，大屏按可用宽度增加；staggered 视图随屏幕旋转重建
        val columns = (resources.displayMetrics.widthPixels / resources.displayMetrics.density / 130)
            .toInt().coerceIn(3, 7)
        BangumiCharacterAdapter(requireContext(), columns)
    }
    private val mViewModel: BangumiCharactersViewModel by lazy {
        ViewModelProvider(requireActivity())[BangumiCharactersViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        mBinding = FragmentCharactersBinding.inflate(inflater, container, false)
        return mBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mBinding.recyclerView.apply {
            val columns = (resources.displayMetrics.widthPixels / resources.displayMetrics.density / 130)
                .toInt().coerceIn(3, 7)
            layoutManager = StaggeredGridLayoutManager(columns, StaggeredGridLayoutManager.VERTICAL)
            adapter = mAdapter
        }
        initObserver()

        mViewModel.loadCharacters(mSubjectId)
    }

    private fun initObserver() {
        mViewModel.state.observe(viewLifecycleOwner) { state ->
            when (state) {
                is BangumiCharacterState.LOADING -> {
                    showLoading()
                }
                is BangumiCharacterState.SUCCESS -> {
                    hideLoading()
                    if (state.data.isEmpty()) {
                        showEmpty()
                        return@observe
                    }
                    mAdapter.updateList(state.data)
                }
                is BangumiCharacterState.ERROR -> {
                    mBinding.recyclerView.visibility = View.GONE
                    mBinding.loadingStateView.showError(message = state.error.text(requireContext())) {
                        mViewModel.loadCharacters(mSubjectId)
                    }
                }
                else -> {}
            }
        }
    }

    private fun showLoading() {
        mBinding.recyclerView.visibility = View.GONE
        mBinding.loadingStateView.showLoading()
    }

    private fun showEmpty() {
        mBinding.recyclerView.visibility = View.GONE
        mBinding.loadingStateView.showEmpty()
    }

    private fun hideLoading() {
        mBinding.recyclerView.visibility = View.VISIBLE
        mBinding.loadingStateView.hide()
    }
}