package com.gaoshiqi.otakumap

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.gaoshiqi.otakumap.databinding.ActivityMainTabBinding
import com.gaoshiqi.otakumap.utils.WindowSizeClass
import com.gaoshiqi.otakumap.utils.windowSizeClass
import kotlinx.coroutines.launch

class MainTabActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainTabBinding
    private var isAppReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !isAppReady }

        super.onCreate(savedInstanceState)
        binding = ActivityMainTabBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupNavigation()
        loadData()
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun setupNavigation() {
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        binding.bottomNavigation.setupWithNavController(navController)

        // 中/大窗口使用 NavigationRail，避免底部导航横跨整屏、切换成本变高
        val useNavigationRail = windowSizeClass() != WindowSizeClass.COMPACT
        binding.navigationRail.visibility = if (useNavigationRail) View.VISIBLE else View.GONE
        binding.bottomNavigation.visibility = if (useNavigationRail) View.GONE else View.VISIBLE
        if (useNavigationRail) {
            binding.navigationRail.setupWithNavController(navController)
        }
    }

    private fun loadData() {
        lifecycleScope.launch {
            isAppReady = true
        }
    }
}
