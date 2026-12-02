# This application uses single-process preferences and never iterates Canvas path segments.
# Fail the build if a source/dependency change starts using the excluded native entry points.
-checkdiscard class androidx.datastore.core.NativeSharedCounter
-checkdiscard class androidx.graphics.path.PathIteratorPreApi34Impl {
    <init>(...);
}
-checkdiscard class androidx.graphics.path.ConicConverter {
    <init>(...);
}
