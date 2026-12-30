package com.koolicream.zelu

/** Hands a made-up text message to the test phone's own message service, so it arrives like any other. Run from the shell of the test phone:
 *  app_process / com.koolicream.zelu.QaInject <raw message in hex>  */
object QaInject {
    @JvmStatic fun main(a: Array<String>) {
        try {
            val pdu = ByteArray(a[0].length / 2) { a[0].substring(it * 2, it * 2 + 2).toInt(16).toByte() }
            val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "isms")
            val s = Class.forName("com.android.internal.telephony.ISms\$Stub").getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, b)
            val m = s.javaClass.methods.first { it.name == "injectSmsPduForSubscriber" }
            val sub = s.javaClass.methods.firstOrNull { it.name == "getPreferredSmsSubscription" }?.invoke(s) ?: 1
            m.invoke(s, sub, pdu, "3gpp", null)
            println("INJECTED sub $sub ${pdu.size} bytes")
        } catch (t: Throwable) { println("INJECT FAILED " + (t.cause ?: t)) }
    }
}
