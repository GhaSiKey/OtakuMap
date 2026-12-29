package com.gaoshiqi.otakumap.homepage

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.gaoshiqi.otakumap.databinding.FragmentScheduleBinding
import com.gaoshiqi.otakumap.schedule.CalendarViewModel
import com.gaoshiqi.otakumap.schedule.adapter.SchedulePagerAdapter
import com.gaoshiqi.otakumap.search.SearchActivity
import com.gaoshiqi.otakumap.utils.BangumiUtils
import com.google.android.material.tabs.TabLayoutMediator
import java.util.Calendar

class ScheduleFragment : Fragment() {

    private var _binding: FragmentScheduleBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CalendarViewModel by lazy {
        ViewModelProvider(requireActivity())[CalendarViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentScheduleBinding.inflate(inflater, container, false)
        return binding.root
    }

    @SuppressLint("NewApi")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initView()
        initObserver()

        viewModel.loadCalendarData()
    }

    private fun initView() {
        val mPagerAdapter = SchedulePagerAdapter(requireActivity())
        binding.viewPager.adapter = mPagerAdapter

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = BangumiUtils.getWeekdayName(position + 1, requireContext())
        }.attach()

        val calendar = Calendar.getInstance()
        var dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        dayOfWeek = if (dayOfWeek == Calendar.SUNDAY) 7 else dayOfWeek - 1
        binding.viewPager.setCurrentItem(dayOfWeek - 1, false)

        binding.btnSearch.setOnClickListener {
            startActivity(Intent(requireContext(), SearchActivity::class.java))
        }
    }

    private fun initObserver() {
        viewModel.errorMessage.observe(viewLifecycleOwner) { errorMessage ->
            errorMessage?.let {
                Toast.makeText(requireContext(), it.text(requireContext()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}