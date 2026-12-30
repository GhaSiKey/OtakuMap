package com.gaoshiqi.otakumap.trending

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.databinding.ActivityAnimeTrendingBinding
import com.gaoshiqi.otakumap.utils.centerContentWithin
import com.gaoshiqi.otakumap.widget.bindPagedList

class AnimeTrendingActivity : AppCompatActivity() {
    private lateinit var mBinding: ActivityAnimeTrendingBinding
    private val mViewModel: AnimeTrendingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        mBinding = ActivityAnimeTrendingBinding.inflate(layoutInflater)
        setContentView(mBinding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        initView()
        initObserve()
    }

    private fun initView() {
        mBinding.recyclerView.layoutManager = LinearLayoutManager(this)
        mBinding.recyclerView.centerContentWithin()
    }

    private fun initObserve() {
        bindPagedList(
            this, mViewModel.state, mBinding.recyclerView, AnimeTrendingAdapter(),
            mBinding.swipeRefreshLayout, mBinding.loadingStateView, mBinding.retryBar,
            refresh = { mViewModel.handleIntent(TrendingIntent.Refresh) },
            loadMore = { mViewModel.handleIntent(TrendingIntent.LoadMore) }
        )
    }
}
