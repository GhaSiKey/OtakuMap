package com.gaoshiqi.otakumap.homepage

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.gaoshiqi.otakumap.databinding.FragmentRankingBinding
import com.gaoshiqi.otakumap.search.SearchActivity
import com.gaoshiqi.otakumap.trending.AnimeTrendingAdapter
import com.gaoshiqi.otakumap.trending.AnimeTrendingViewModel
import com.gaoshiqi.otakumap.trending.TrendingIntent
import com.gaoshiqi.otakumap.utils.centerContentWithin
import com.gaoshiqi.otakumap.utils.centerWithin
import com.gaoshiqi.otakumap.widget.bindPagedList

class RankingFragment : Fragment() {

    private var _binding: FragmentRankingBinding? = null
    private val binding get() = _binding!!

    private val mViewModel: AnimeTrendingViewModel by lazy {
        ViewModelProvider(requireActivity())[AnimeTrendingViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentRankingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initView()
        initObserve()
    }

    private fun initView() {
        binding.recyclerViewRanking.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerViewRanking.centerContentWithin()
        binding.btnSearch.centerWithin()

        binding.btnSearch.setOnClickListener {
            startActivity(Intent(requireContext(), SearchActivity::class.java))
        }
    }

    private fun initObserve() {
        bindPagedList(
            viewLifecycleOwner, mViewModel.state, binding.recyclerViewRanking, AnimeTrendingAdapter(),
            binding.swipeRefreshLayout, binding.loadingStateView, binding.retryBar,
            refresh = { mViewModel.handleIntent(TrendingIntent.Refresh) },
            loadMore = { mViewModel.handleIntent(TrendingIntent.LoadMore) }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
