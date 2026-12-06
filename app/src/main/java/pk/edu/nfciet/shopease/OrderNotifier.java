package pk.edu.nfciet.shopease;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

public class OrderNotifier {

    private static final String CHANNEL_ID = "orders";

    public static void show(Context ctx, String orderId) {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Orders", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Updates about your orders");
        ctx.getSystemService(NotificationManager.class).createNotificationChannel(channel);

        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent open = new Intent(ctx, ProductListActivity.class);
        PendingIntent tap = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shopping_cart)
                .setContentTitle("Order placed")
                .setContentText("Order " + orderId + ": delivery in 3-5 days.")
                .setContentIntent(tap)
                .setAutoCancel(true);

        NotificationManagerCompat.from(ctx).notify(1001, b.build());
    }
}