package com.setlistlab.analysis;

import com.setlistlab.contracts.SetlistSnapshot;
import com.setlistlab.contracts.TrackResolution;
import java.util.List;

public interface CutSelectionStrategy {
    CutSelection select(SetlistSnapshot snapshot, List<TrackResolution> resolutions);
}
