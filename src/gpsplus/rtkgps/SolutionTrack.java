package gpsplus.rtkgps;

import android.graphics.Color;
import gpsplus.rtkgps.view.SolutionView;
import gpsplus.rtklib.RtkCommon;
import gpsplus.rtklib.RtkCommon.Position3d;
import gpsplus.rtklib.Solution;
import gpsplus.rtklib.constants.SolutionStatus;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.sources.GeoJsonOptions;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;
import org.maplibre.geojson.Polygon;

/** Draws the track, the current position and its accuracy on the map */
class SolutionTrack {

    private static final int MAX_POINTS = 2000;

    /** Closer points with the same status are not added to the track */
    private static final double MIN_DISTANCE = 0.01;

    private static final double EARTH_RADIUS = 6378137.0;

    private static final int CIRCLE_POINTS = 64;

    private static final String SOURCE_LINE = "rtk-line";
    private static final String SOURCE_POINTS = "rtk-points";
    private static final String SOURCE_ACCURACY = "rtk-accuracy";
    private static final String SOURCE_POSITION = "rtk-position";
    private static final String PROPERTY_COLOR = "color";

    private static class TrackPoint {
        final double lat, lon;
        final SolutionStatus status;
        final Feature feature;

        TrackPoint(double lat, double lon, SolutionStatus status) {
            this.lat = lat;
            this.lon = lon;
            this.status = status;
            this.feature = createPoint(lat, lon, status);
        }
    }

    private final ArrayDeque<TrackPoint> mPoints = new ArrayDeque<>();

    private GeoJsonSource mLineSource, mPointsSource, mAccuracySource, mPositionSource;
    private Feature mPosition, mAccuracy;

    /** Add the layers to a newly loaded map style */
    void attach(Style style) {
        mLineSource = createSource(SOURCE_LINE);
        mPointsSource = createSource(SOURCE_POINTS);
        mAccuracySource = createSource(SOURCE_ACCURACY);
        mPositionSource = createSource(SOURCE_POSITION);
        style.addSource(mLineSource);
        style.addSource(mPointsSource);
        style.addSource(mAccuracySource);
        style.addSource(mPositionSource);

        final Expression color = Expression.toColor(Expression.get(PROPERTY_COLOR));

        style.addLayer(
                new FillLayer("rtk-accuracy-layer", SOURCE_ACCURACY)
                        .withProperties(
                                PropertyFactory.fillColor(color),
                                PropertyFactory.fillOpacity(0.2f)));
        style.addLayer(
                new LineLayer("rtk-accuracy-outline-layer", SOURCE_ACCURACY)
                        .withProperties(
                                PropertyFactory.lineColor(color), PropertyFactory.lineWidth(1.5f)));
        style.addLayer(
                new LineLayer("rtk-line-layer", SOURCE_LINE)
                        .withProperties(
                                PropertyFactory.lineColor(Color.DKGRAY),
                                PropertyFactory.lineWidth(1.5f),
                                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)));
        style.addLayer(
                new CircleLayer("rtk-points-layer", SOURCE_POINTS)
                        .withProperties(
                                PropertyFactory.circleColor(color),
                                PropertyFactory.circleRadius(3.0f)));
        style.addLayer(
                new CircleLayer("rtk-position-layer", SOURCE_POSITION)
                        .withProperties(
                                PropertyFactory.circleColor(color),
                                PropertyFactory.circleRadius(6.0f),
                                PropertyFactory.circleStrokeColor(Color.BLACK),
                                PropertyFactory.circleStrokeWidth(2.0f)));

        updateTrack();
        updatePosition();
    }

    /** The sources are not usable after the style or the map is gone */
    void detach() {
        mLineSource = mPointsSource = mAccuracySource = mPositionSource = null;
    }

    void addSolutions(Solution[] solutions) {
        boolean changed = false;
        for (Solution s : solutions) changed |= addSolution(s);
        if (changed) updateTrack();
    }

    /**
     * @param lat, lon degrees
     * @param accuracy radius in meters, 0 if not known
     */
    void setPosition(double lat, double lon, double accuracy, SolutionStatus status) {
        mPosition = createPoint(lat, lon, status);
        mAccuracy = accuracy > 0 ? createCircle(lat, lon, accuracy, status) : null;
        updatePosition();
    }

    private boolean addSolution(Solution solution) {
        final SolutionStatus status = solution.getSolutionStatus();
        if (status == SolutionStatus.NONE) return false;

        final Position3d pos = RtkCommon.ecef2pos(solution.getPosition());
        final double lat = Math.toDegrees(pos.getLat());
        final double lon = Math.toDegrees(pos.getLon());

        final TrackPoint last = mPoints.peekLast();
        if (last != null
                && last.status == status
                && distance(last.lat, last.lon, lat, lon) < MIN_DISTANCE) return false;

        mPoints.addLast(new TrackPoint(lat, lon, status));
        if (mPoints.size() > MAX_POINTS) mPoints.removeFirst();
        return true;
    }

    private void updateTrack() {
        if (mPointsSource == null) return;
        final List<Feature> features = new ArrayList<>(mPoints.size());
        final List<Point> line = new ArrayList<>(mPoints.size());
        for (TrackPoint p : mPoints) {
            features.add(p.feature);
            line.add(Point.fromLngLat(p.lon, p.lat));
        }
        mPointsSource.setGeoJson(FeatureCollection.fromFeatures(features));
        if (line.size() > 1) mLineSource.setGeoJson(LineString.fromLngLats(line));
    }

    private void updatePosition() {
        if (mPositionSource == null || mPosition == null) return;
        mPositionSource.setGeoJson(mPosition);
        mAccuracySource.setGeoJson(
                FeatureCollection.fromFeatures(
                        mAccuracy == null
                                ? Collections.<Feature>emptyList()
                                : Collections.singletonList(mAccuracy)));
    }

    private static GeoJsonSource createSource(String id) {
        // The default precision is a few centimeters, too coarse for RTK
        return new GeoJsonSource(
                id,
                FeatureCollection.fromFeatures(new ArrayList<Feature>()),
                new GeoJsonOptions().withMaxZoom(24).withTolerance(0.1f));
    }

    private static Feature createPoint(double lat, double lon, SolutionStatus status) {
        final Feature f = Feature.fromGeometry(Point.fromLngLat(lon, lat));
        f.addStringProperty(PROPERTY_COLOR, toHtmlColor(status));
        return f;
    }

    private static Feature createCircle(
            double lat, double lon, double radius, SolutionStatus status) {
        final List<Point> ring = new ArrayList<>(CIRCLE_POINTS + 1);
        final double dLat = Math.toDegrees(radius / EARTH_RADIUS);
        final double dLon = dLat / Math.cos(Math.toRadians(lat));
        for (int i = 0; i <= CIRCLE_POINTS; ++i) {
            final double a = 2 * Math.PI * (i % CIRCLE_POINTS) / CIRCLE_POINTS;
            ring.add(Point.fromLngLat(lon + dLon * Math.sin(a), lat + dLat * Math.cos(a)));
        }
        final Feature f =
                Feature.fromGeometry(Polygon.fromLngLats(Collections.singletonList(ring)));
        f.addStringProperty(PROPERTY_COLOR, toHtmlColor(status));
        return f;
    }

    private static String toHtmlColor(SolutionStatus status) {
        return String.format(Locale.US, "#%06x", SolutionView.getStatusColor(status) & 0xffffff);
    }

    /** Distance in meters, for nearby points */
    static double distance(double lat1, double lon1, double lat2, double lon2) {
        final double dy = Math.toRadians(lat2 - lat1);
        final double dx = Math.toRadians(lon2 - lon1) * Math.cos(Math.toRadians((lat1 + lat2) / 2));
        return EARTH_RADIUS * Math.sqrt(dx * dx + dy * dy);
    }
}
