package com.nuvio.app.testing

/**
 * Base class for common tests whose code reads app strings (`getString`, `localizedString`).
 * Plain JUnit on Android has no resources ("Method getSystem in android.content.res.Resources not
 * mocked"), so there these tests run with Robolectric. Other platforms need nothing.
 */
expect abstract class AppStringsTest()
