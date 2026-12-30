package com.gaoshiqi.otakumap.schedule

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.WindowInsets
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.gaoshiqi.otakumap.databinding.ActivityBangumiApiTestBinding
import com.gaoshiqi.otakumap.utils.BangumiUtils

class BangumiTodayActivity : AppCompatActivity() {
    private lateinit var mBinding: ActivityBangumiApiTestBinding
    private lateinit var viewModel: CalendarViewModel


    @SuppressLint("NewApi")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        mBinding = ActivityBangumiApiTestBinding.inflate(layoutInflater)
        setContentView(mBinding.root)
        // 设置顶部 padding 以适配状态栏/导航栏
        mBinding.root.setOnApplyWindowInsetsListener { view, insets ->
            val topInset = insets.getInsets(WindowInsets.Type.statusBars()).top
            val bottomInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            view.setPadding(0, topInset, 0, bottomInset)
            insets
        }
        viewModel = ViewModelProvider(this)[CalendarViewModel::class.java]

        mBinding.rvBangumiList.layoutManager = LinearLayoutManager(this)
        viewModel.bindDay(this, BangumiUtils.getTodayWeekdayId(), mBinding.rvBangumiList, mBinding.loadingStateView)
        viewModel.ensureLoaded()
    }
}
