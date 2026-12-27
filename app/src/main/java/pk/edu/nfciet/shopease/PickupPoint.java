package pk.edu.nfciet.shopease;

import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.Exclude;

public class PickupPoint {
    @DocumentId public String id;
    public String name, address;
    public double lat, lng;
    @Exclude public float distance = -1; // metres; -1 = not known yet (Step 4)

    public PickupPoint() { } // required by Firestore
}
