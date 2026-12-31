package com.inkbound.diary;
import android.bluetooth.BluetoothDevice;
import org.robolectric.annotation.Implements;
/** Robolectric 4.17's stock Bluetooth shadow references a type absent from API 29/35.
 * These Activity tests don't exercise Bluetooth; real audio playback is checked on-device. */
@Implements(BluetoothDevice.class)
public class CompatibleBluetoothShadow {}
