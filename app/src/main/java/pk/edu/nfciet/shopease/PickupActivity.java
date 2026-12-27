package pk.edu.nfciet.shopease;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class PickupActivity extends AppCompatActivity {
    private static final String TAG = "PICKUP_DEBUG";

    private final List<PickupPoint> points = new ArrayList<>();
    private PickupAdapter adapter;
    private TextView tvStatus;
    private MapView osm;

    private FusedLocationProviderClient client;
    private Marker userMarker;
    private Polygon accuracyCircle;
    private GeoPoint lastUserPoint;
    private float lastAccuracyMeters = 50f;

    private final ActivityResultLauncher<String[]> askLocation =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean ok = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (ok) {
                    findNearest();
                } else {
                    tvStatus.setText("Location not allowed. Choose a point from the list.");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName()); // required by OSM servers
        setContentView(R.layout.activity_pickup);

        View root = findViewById(R.id.rootPickup);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        setSupportActionBar(findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        osm = findViewById(R.id.osmMap);
        osm.setTileSource(TileSourceFactory.MAPNIK);
        osm.setBuiltInZoomControls(false);
        osm.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        osm.setMultiTouchControls(true);
        osm.getController().setZoom(13.0);
        osm.getController().setCenter(new GeoPoint(31.4187, 73.0791));

        tvStatus = findViewById(R.id.tvStatus);
        RecyclerView rv = findViewById(R.id.rvPoints);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PickupAdapter(points, this::pick, this::openInMaps);
        rv.setAdapter(adapter);

        loadPoints();

        client = LocationServices.getFusedLocationProviderClient(this);
        findViewById(R.id.btnNearest).setOnClickListener(v -> onFindNearestClicked());
    }

    private void onFindNearestClicked() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            findNearest();
            return;
        }
        askLocation.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    @SuppressLint("MissingPermission")
    private void findNearest() {
        tvStatus.setText("Finding your location...");
        client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener(loc -> {
                    if (loc == null) {
                        tvStatus.setText("Turn on location and try again.");
                        return;
                    }
                    showNearest(loc);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Location fetch failed", e);
                    tvStatus.setText("Could not get your location.");
                });
    }

    private void showNearest(Location me) {
        if (points.isEmpty()) return;

        for (PickupPoint p : points) {
            float[] out = new float[1];
            Location.distanceBetween(me.getLatitude(), me.getLongitude(), p.lat, p.lng, out);
            p.distance = out[0];
        }

        Collections.sort(points, (a, b) -> Float.compare(a.distance, b.distance));
        if (adapter != null) adapter.notifyDataSetChanged();

        PickupPoint nearest = points.get(0);
        tvStatus.setText(String.format(Locale.US, "Nearest: %s %.1f km",
                nearest.name, nearest.distance / 1000f));

        lastUserPoint = new GeoPoint(me.getLatitude(), me.getLongitude());
        lastAccuracyMeters = me.getAccuracy();
        if (osm != null) {
            addOrUpdateUserMarker(lastUserPoint, lastAccuracyMeters);

            double north = Math.max(me.getLatitude(), nearest.lat);
            double south = Math.min(me.getLatitude(), nearest.lat);
            double east = Math.max(me.getLongitude(), nearest.lng);
            double west = Math.min(me.getLongitude(), nearest.lng);

            if (Math.abs(north - south) < 0.001 && Math.abs(east - west) < 0.001) {
                osm.getController().animateTo(lastUserPoint);
                osm.getController().setZoom(15.0);
            } else {
                BoundingBox both = new BoundingBox(north, east, south, west);
                osm.zoomToBoundingBox(both, true, 140);
            }
            osm.invalidate();
        }
    }

    private void addOrUpdateUserMarker(GeoPoint gp, float accuracyMeters) {
        if (osm == null || gp == null) return;

        float radius = accuracyMeters > 0f ? Math.min(accuracyMeters, 300f) : 50f;

        if (accuracyCircle == null) {
            accuracyCircle = new Polygon(osm);
            accuracyCircle.setFillColor(0x281A73E8);
            accuracyCircle.setStrokeColor(0x661A73E8);
            accuracyCircle.setStrokeWidth(2f);
            osm.getOverlays().add(accuracyCircle);
        } else if (!osm.getOverlays().contains(accuracyCircle)) {
            osm.getOverlays().add(accuracyCircle);
        }
        accuracyCircle.setPoints(Polygon.pointsAsCircle(gp, radius));

        if (userMarker == null) {
            userMarker = new Marker(osm);
            userMarker.setTitle(getString(R.string.pickup_you_are_here));
            userMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            Drawable blueDot = ContextCompat.getDrawable(this, R.drawable.ic_user_dot);
            if (blueDot != null) {
                userMarker.setIcon(blueDot);
            }
            osm.getOverlays().add(userMarker);
        } else if (!osm.getOverlays().contains(userMarker)) {
            osm.getOverlays().add(userMarker);
        }
        userMarker.setPosition(gp);
    }

    private void loadPoints() {
        FirebaseFirestore.getInstance().collection("pickupPoints").get()
                .addOnSuccessListener(snap -> {
                    points.clear();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        PickupPoint p = doc.toObject(PickupPoint.class);
                        if (p == null) continue;

                        if (p.id == null || p.id.trim().isEmpty()) {
                            p.id = doc.getId();
                        }
                        if (p.name == null || p.name.trim().isEmpty()) {
                            String docName = doc.getString("name");
                            p.name = (docName != null && !docName.trim().isEmpty()) ? docName : doc.getId();
                        }
                        if (p.address == null) {
                            p.address = doc.getString("address");
                        }
                        if (p.lat == 0.0) {
                            p.lat = parseCoord(doc.get("lat"));
                        }
                        if (p.lng == 0.0) {
                            p.lng = parseCoord(doc.get("lng"));
                        }
                        points.add(p);
                    }

                    if (adapter != null) adapter.notifyDataSetChanged();
                    if (tvStatus != null) {
                        tvStatus.setText(getString(R.string.pickup_points_count, points.size()));
                    }
                    showMarkers();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Firestore load failed", e);
                    if (tvStatus != null) tvStatus.setText(R.string.pickup_load_error);
                });
    }

    private double parseCoord(Object val) {
        if (val instanceof Number) return ((Number) val).doubleValue();
        if (val instanceof String) {
            try {
                return Double.parseDouble(((String) val).trim());
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private void showMarkers() {
        if (osm == null || points.isEmpty()) return;
        osm.getOverlays().clear();
        userMarker = null;
        accuracyCircle = null;

        Drawable pinDrawable = ContextCompat.getDrawable(this, R.drawable.ic_pickup_pin);
        BoundingBox box = null;
        int validCount = 0;
        GeoPoint firstValid = null;

        for (PickupPoint p : points) {
            Log.d(TAG, p.name + " -> lat=" + p.lat + ", lng=" + p.lng);

            boolean validLat = p.lat >= 23.0 && p.lat <= 37.5;
            boolean validLng = p.lng >= 60.0 && p.lng <= 78.0;
            if (!validLat || !validLng) {
                Log.w(TAG, "Skipping invalid coords for: " + p.name);
                continue;
            }

            GeoPoint gp = new GeoPoint(p.lat, p.lng);
            if (firstValid == null) firstValid = gp;

            Marker m = new Marker(osm);
            m.setPosition(gp);
            m.setTitle(p.name);
            m.setSnippet(p.address);
            if (pinDrawable != null) {
                m.setIcon(pinDrawable);
            }
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            m.setRelatedObject(p);
            osm.getOverlays().add(m);
            validCount++;

            if (box == null) {
                box = new BoundingBox(p.lat, p.lng, p.lat, p.lng);
            } else {
                box = new BoundingBox(
                        Math.max(box.getLatNorth(), p.lat),
                        Math.max(box.getLonEast(), p.lng),
                        Math.min(box.getLatSouth(), p.lat),
                        Math.min(box.getLonWest(), p.lng)
                );
            }
        }

        if (lastUserPoint != null) {
            addOrUpdateUserMarker(lastUserPoint, lastAccuracyMeters);
        }

        if (validCount == 1) {
            final GeoPoint single = firstValid;
            osm.post(() -> {
                osm.getController().setZoom(14.5);
                osm.getController().setCenter(single);
            });
        } else if (box != null && validCount > 1) {
            final BoundingBox finalBox = box;
            osm.post(() -> {
                osm.zoomToBoundingBox(finalBox, true, 120);
                if (osm.getZoomLevelDouble() > 15.0) {
                    osm.getController().setZoom(15.0);
                }
            });
        }
        osm.invalidate();
    }

    private void pick(PickupPoint p) {
        Intent data = new Intent();
        data.putExtra("id", p.id);
        data.putExtra("name", p.name);
        data.putExtra("address", p.address);
        data.putExtra("lat", p.lat);
        data.putExtra("lng", p.lng);
        setResult(RESULT_OK, data);
        finish();
    }

    private void openInMaps(PickupPoint p) {
        Uri uri = Uri.parse("geo:" + p.lat + "," + p.lng
                + "?q=" + p.lat + "," + p.lng + "(" + Uri.encode(p.name) + ")");
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No map app found on this phone.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (osm != null) osm.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (osm != null) osm.onPause();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
