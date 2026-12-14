package cz.mhdbrno.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import cz.mhdbrno.app.ui.App
import cz.mhdbrno.app.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val povoleni = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.najdiPolohu()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(vm) }
        if (savedInstanceState == null) {
            // Náhledové snímky z emulátoru: pevná poloha / zastávka / linky z parametrů spuštění.
            val lat = intent.getStringExtra("lat")?.toDoubleOrNull()
            val lon = intent.getStringExtra("lon")?.toDoubleOrNull()
            val zastavka = intent.getStringExtra("zastavka")
            val linky = intent.getStringExtra("linky")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            intent.getStringExtra("jizda_cil")?.toIntOrNull()?.let { vm.nahledJizda = it }
            vm.nahledPrestup = intent.getStringExtra("prestup")
            vm.nahledCesta = intent.getStringExtra("cesta")
            vm.nahledMapa = intent.getStringExtra("mapa") != null
            when {
                zastavka != null -> {
                    if (lat != null && lon != null) vm.nastavPolohu(lat, lon)
                    vm.otevriPodleJmena(zastavka, linky)
                }
                lat != null && lon != null -> vm.nastavPolohu(lat, lon)
                maPovoleni() -> vm.najdiPolohu()
                else -> povoleni.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    }

    private fun maPovoleni() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun pozadejOPolohu() {
        if (maPovoleni()) vm.najdiPolohu()
        else povoleni.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    override fun onStart() {
        super.onStart()
        vm.naPopredi()
    }

    override fun onStop() {
        vm.naPozadi()
        super.onStop()
    }
}
