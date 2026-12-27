package pk.edu.nfciet.shopease;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.util.ArrayList;
import java.util.List;

public class PickupActivity extends AppCompatActivity {
    private static final String TAG = "PICKUP_DEBUG";

    private final List<PickupPoint> points = new ArrayList<>();
    private PickupAdapter adapter;
    private TextView tvStatus;
    private MapView osm;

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
    }

    private void loadPoints() {
        FirebaseFirestore.getInstance().collection("pickupPoints").get()
                .addOnSuccessListener(snap -> {
                    points.clear();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        PickupPoint p = doc.toObject(PickupPoint.class);
                        if (p == null) continue;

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
        // Step 5 fills this in
        Toast.makeText(this, p.name, Toast.LENGTH_SHORT).show();
    }

    private void openInMaps(PickupPoint p) {
        // Step 4 fills this in
        Toast.makeText(this, R.string.pickup_directions_later, Toast.LENGTH_SHORT).show();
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
