package com.gaoshiqi.otakumap.detail.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.gaoshiqi.otakumap.databinding.FragmentCommentsBinding
import com.gaoshiqi.otakumap.detail.adapter.BangumiCommentAdapter
import com.gaoshiqi.otakumap.detail.viewmodel.CommentsIntent
import com.gaoshiqi.otakumap.detail.viewmodel.CommentsViewModel
import com.gaoshiqi.otakumap.widget.bindPagedList

/**
 * Created by gaoshiqi
 * on 2025/7/17 18:13
 * email: gaoshiqi@bilibili.com
 */
class CommentsFragment: Fragment() {

    companion object {
        private const val ARG_SUBJECT_ID = "subject_id"

        fun newInstance(tabType: Int): CommentsFragment {
            return CommentsFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SUBJECT_ID, tabType)
                }
            }
        }
    }

    private val mSubjectId: Int by lazy {
        arguments?.getInt(ARG_SUBJECT_ID, 0)?: 0
    }
    private lateinit var mBinding: FragmentCommentsBinding
    private val mViewModel: CommentsViewModel by lazy {
        ViewModelProvider(this, CommentsViewModelFactory(mSubjectId))[CommentsViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        mBinding = FragmentCommentsBinding.inflate(inflater, container, false)
        return mBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mBinding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        bindPagedList(
            viewLifecycleOwner, mViewModel.state, mBinding.recyclerView, BangumiCommentAdapter(),
            mBinding.swipeRefreshLayout, mBinding.loadingStateView, mBinding.retryBar,
            refresh = { mViewModel.handleIntent(CommentsIntent.Refresh) },
            loadMore = { mViewModel.handleIntent(CommentsIntent.LoadMore) }
        )
    }
}

@Suppress("UNCHECKED_CAST")
class CommentsViewModelFactory(private val mSubjectId: Int): ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CommentsViewModel::class.java)) {
            return CommentsViewModel(mSubjectId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
