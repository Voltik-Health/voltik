package com.voltikhealth.app.data.healthconnect

import androidx.annotation.StringRes
import androidx.health.connect.client.records.ExerciseSessionRecord as Session
import com.voltikhealth.app.R
import com.voltikhealth.app.domain.Intensity

/** The name shown in the diary when the watch gave the session no title. */
@StringRes
internal fun exerciseName(type: Int): Int = when (type) {
    Session.EXERCISE_TYPE_WALKING -> R.string.activity_walk
    Session.EXERCISE_TYPE_RUNNING, Session.EXERCISE_TYPE_RUNNING_TREADMILL -> R.string.exercise_running
    Session.EXERCISE_TYPE_BIKING, Session.EXERCISE_TYPE_BIKING_STATIONARY -> R.string.exercise_cycling
    Session.EXERCISE_TYPE_SWIMMING_POOL, Session.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> R.string.exercise_swimming
    Session.EXERCISE_TYPE_HIKING -> R.string.exercise_hiking
    Session.EXERCISE_TYPE_STRENGTH_TRAINING, Session.EXERCISE_TYPE_WEIGHTLIFTING, Session.EXERCISE_TYPE_CALISTHENICS -> R.string.exercise_strength
    Session.EXERCISE_TYPE_YOGA -> R.string.exercise_yoga
    Session.EXERCISE_TYPE_PILATES -> R.string.exercise_pilates
    Session.EXERCISE_TYPE_STRETCHING -> R.string.exercise_stretching
    Session.EXERCISE_TYPE_DANCING -> R.string.exercise_dancing
    Session.EXERCISE_TYPE_SOCCER -> R.string.exercise_football
    Session.EXERCISE_TYPE_TENNIS -> R.string.exercise_tennis
    Session.EXERCISE_TYPE_ROWING, Session.EXERCISE_TYPE_ROWING_MACHINE -> R.string.exercise_rowing
    Session.EXERCISE_TYPE_ELLIPTICAL -> R.string.exercise_elliptical
    Session.EXERCISE_TYPE_STAIR_CLIMBING, Session.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> R.string.exercise_stairs
    else -> R.string.exercise_other
}

/** The usual effort of an exercise, for sessions without a heart rate. */
internal fun usualIntensity(type: Int): Intensity = when (type) {
    Session.EXERCISE_TYPE_WALKING, Session.EXERCISE_TYPE_YOGA, Session.EXERCISE_TYPE_PILATES, Session.EXERCISE_TYPE_STRETCHING,
    Session.EXERCISE_TYPE_GUIDED_BREATHING, Session.EXERCISE_TYPE_GOLF -> Intensity.Light
    Session.EXERCISE_TYPE_RUNNING, Session.EXERCISE_TYPE_RUNNING_TREADMILL, Session.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
    Session.EXERCISE_TYPE_BOOT_CAMP, Session.EXERCISE_TYPE_BOXING, Session.EXERCISE_TYPE_MARTIAL_ARTS, Session.EXERCISE_TYPE_SOCCER,
    Session.EXERCISE_TYPE_BASKETBALL, Session.EXERCISE_TYPE_HANDBALL, Session.EXERCISE_TYPE_RUGBY, Session.EXERCISE_TYPE_SQUASH,
    Session.EXERCISE_TYPE_ROCK_CLIMBING -> Intensity.Vigorous
    else -> Intensity.Moderate
}
