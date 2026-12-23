package io.github.benedibiskit.imhelper

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        WindowInsetsControllerCompat(window, window.decorView)
            .hide(WindowInsetsCompat.Type.statusBars())

        val bottomNavigation =
            findViewById<BottomNavigationView>(R.id.bottomNavigation)
        val header = findViewById<View>(R.id.header)
        val navigationPaddingBottom = bottomNavigation.paddingBottom

        // Контент остаётся полноэкранным, а фон нижней навигации заполняет область системных панелей.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                0
            )
            bottomNavigation.setPadding(
                bottomNavigation.paddingLeft,
                bottomNavigation.paddingTop,
                bottomNavigation.paddingRight,
                navigationPaddingBottom + systemBars.bottom
            )

            insets
        }

        val account = LocalAuthStore(this)
        val locked = account.isRegistered() && !account.isAuthenticated()
        bottomNavigation.visibility = if (locked) View.GONE else View.VISIBLE
        if (locked) header.visibility = View.GONE

        // Подключаем обработчик нижней навигации
        bottomNavigation.setOnItemSelectedListener { item ->
            if (item.itemId != R.id.nav_profile && account.isRegistered() && !account.isAuthenticated()) {
                return@setOnItemSelectedListener false
            }
            when (item.itemId) {
                R.id.nav_health -> {
                    header.visibility = View.VISIBLE
                    openFragment(HomeFragment())
                    true
                }

                R.id.nav_medications -> {
                    header.visibility = View.VISIBLE
                    openFragment(PillsFragment())
                    true
                }

                R.id.nav_records -> {
                    header.visibility = View.VISIBLE
                    openFragment(CalendarFragment())
                    true
                }

                R.id.nav_profile -> {
                    val authenticated = LocalAuthStore(this).isAuthenticated()
                    header.visibility = if (authenticated) View.VISIBLE else View.GONE
                    openFragment(
                        if (authenticated) {
                            ProfileFragment()
                        } else {
                            LoginFragment()
                        }
                    )
                    true
                }

                else -> false
            }
        }

        if (savedInstanceState == null) {
            if (!locked && intent.action == MedicineReminders.OPEN_MEDICINES) {
                bottomNavigation.selectedItemId = R.id.nav_medications
            } else if (account.isRegistered()) {
                bottomNavigation.selectedItemId = R.id.nav_profile
            } else {
                openFragment(HomeFragment())
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == MedicineReminders.OPEN_MEDICINES) {
            val account = LocalAuthStore(this)
            if (account.isRegistered() && !account.isAuthenticated()) return
            findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_medications
        }
    }

    fun showAuthenticatedProfile() {
        findViewById<View>(R.id.bottomNavigation).visibility = View.VISIBLE
        findViewById<View>(R.id.header).visibility = View.VISIBLE
        supportFragmentManager.popBackStackImmediate(
            null,
            FragmentManager.POP_BACK_STACK_INCLUSIVE
        )
        val bottomNavigation = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        if (bottomNavigation.selectedItemId == R.id.nav_profile) {
            openFragment(ProfileFragment())
        } else {
            bottomNavigation.selectedItemId = R.id.nav_profile
        }
    }

    fun showLoginScreen() {
        findViewById<View>(R.id.bottomNavigation).visibility = View.GONE
        findViewById<View>(R.id.header).visibility = View.GONE
        supportFragmentManager.popBackStackImmediate(
            null,
            FragmentManager.POP_BACK_STACK_INCLUSIVE
        )
        val bottomNavigation = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        if (bottomNavigation.selectedItemId == R.id.nav_profile) {
            openFragment(LoginFragment())
        } else {
            bottomNavigation.selectedItemId = R.id.nav_profile
        }
    }

    // Заменяем содержимое области фрагмента
    private fun openFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}
