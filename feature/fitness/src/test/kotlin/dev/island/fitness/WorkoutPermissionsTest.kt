package dev.island.fitness

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
import android.location.LocationManager
import dev.island.fitness.ui.fitnessPermissions
import dev.island.fitness.workout.workoutServiceType
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutPermissionsTest {
    @Test
    fun workoutAndProfileRequestBothLocationPermissionsTogether() {
        val gps = setOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        val profile = gps + Manifest.permission.ACTIVITY_RECOGNITION
        assertEquals(gps, fitnessPermissions(gpsOnly = true, sdk = 35).toSet())
        assertEquals(profile, fitnessPermissions(gpsOnly = false, sdk = 31).toSet())
        assertEquals(profile + Manifest.permission.POST_NOTIFICATIONS, fitnessPermissions(gpsOnly = false, sdk = 33).toSet())
    }

    @Test
    fun modernWorkoutsUseOnlyPermittedServiceTypes() {
        val full = context(activity = true, preciseLocation = true)
        assertEquals(FOREGROUND_SERVICE_TYPE_HEALTH or FOREGROUND_SERVICE_TYPE_LOCATION, full.workoutServiceType(true, 34))
        assertEquals(FOREGROUND_SERVICE_TYPE_HEALTH, full.workoutServiceType(false, 34))
        assertEquals(FOREGROUND_SERVICE_TYPE_LOCATION, context(preciseLocation = true).workoutServiceType(true, 35))
        assertEquals(FOREGROUND_SERVICE_TYPE_HEALTH, context(activity = true).workoutServiceType(true, 35))
    }

    @Test
    fun modernWorkoutsSkipServiceWhenNoTypeQualifies() {
        assertNull(context().workoutServiceType(true, 34))
        assertNull(context(preciseLocation = true).workoutServiceType(false, 34))
        assertNull(context(preciseLocation = true, locationEnabled = false).workoutServiceType(true, 34))
    }

    @Test
    fun olderWorkoutsCanStillUseAnUntypedService() {
        assertEquals(0, context().workoutServiceType(false, 33))
        assertEquals(FOREGROUND_SERVICE_TYPE_LOCATION, context(preciseLocation = true).workoutServiceType(true, 31))
    }

    private fun context(
        activity: Boolean = false,
        preciseLocation: Boolean = false,
        locationEnabled: Boolean = true,
    ): Context {
        val manager = mockk<LocationManager>()
        every { manager.isLocationEnabled } returns locationEnabled
        val context = mockk<Context>()
        every { context.getSystemService(LocationManager::class.java) } returns manager
        every { context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) } returns
            if (activity) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        every { context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) } returns
            if (preciseLocation) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        return context
    }
}
