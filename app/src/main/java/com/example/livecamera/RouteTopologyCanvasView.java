package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

/**
 * Interactive Clear-Sky Journal route topology Canvas view supporting 1:1 Web Mercator
 * real-map backdrops and 28dp tactile node hit-testing.
 */
public class RouteTopologyCanvasView extends View {

    private static final float NODE_HIT_RADIUS_DP = 28f;

    public interface OnNodeSelectedListener {
        void onNodeSelected(int nodeIndex, @NonNull RouteTopologyHelper.TopologyStop stop);
    }

    @Nullable
    private RouteTopologyHelper.TopologyModel topologyModel;
    @NonNull
    private AppThemeStyler.Palette palette;
    private int selectedNodeIndex = -1;
    @Nullable
    private OnNodeSelectedListener onNodeSelectedListener;

    @Nullable
    private Bitmap mapBackdrop;
    @Nullable
    private String mapAttribution;
    @Nullable
    private RouteTopologyHelper.MapViewport cachedViewport;
    private int cachedViewportWidth = 0;
    private int cachedViewportHeight = 0;

    private int backdropGeneration = 0;
    @Nullable
    private RouteTopologyHelper.TopologyModel lastRequestedModel;
    private int lastRequestedWidth = 0;
    private int lastRequestedHeight = 0;
    private boolean lastRequestedDark = false;

    public RouteTopologyCanvasView(@NonNull Context context) {
        super(context);
        this.palette = AppThemeStyler.resolvePalette(context);
        initView();
    }

    public RouteTopologyCanvasView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        this.palette = AppThemeStyler.resolvePalette(context);
        initView();
    }

    public RouteTopologyCanvasView(
            @NonNull Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr
    ) {
        super(context, attrs, defStyleAttr);
        this.palette = AppThemeStyler.resolvePalette(context);
        initView();
    }

    private void initView() {
        setClickable(true);
        setTag(AppThemeStyler.TAG_KEEP_STYLE);
    }

    public void setTopologyModel(
            @Nullable RouteTopologyHelper.TopologyModel model,
            @NonNull AppThemeStyler.Palette palette
    ) {
        boolean modelChanged = (this.topologyModel != model);
        boolean darkChanged = (this.palette.isDark != (palette != null ? palette.isDark : this.palette.isDark));
        this.topologyModel = model;
        this.palette = palette != null ? palette : AppThemeStyler.resolvePalette(getContext());
        if (model == null || model.isEmpty() || selectedNodeIndex >= model.nodes.size()) {
            selectedNodeIndex = -1;
        }
        if (modelChanged) {
            cachedViewport = null;
            cachedViewportWidth = 0;
            cachedViewportHeight = 0;
            mapBackdrop = null;
            mapAttribution = null;
        } else if (darkChanged) {
            mapBackdrop = null;
            mapAttribution = null;
        }
        if (model == null || model.isEmpty()) {
            setContentDescription("足迹路线拓扑，暂无站点");
        } else if (model.isGeographic) {
            setContentDescription(model.modeBadgeText + "，" + model.spanBadgeText);
        } else {
            setContentDescription("时间脉络，共 " + model.totalCount + " 站");
        }
        requestMapBackdropIfNeeded();
        invalidate();
    }

    public void setSelectedNodeIndex(int index) {
        int resolved = index;
        if (resolved < 0) {
            resolved = -1;
        } else if (topologyModel != null && resolved >= topologyModel.nodes.size()) {
            resolved = -1;
        }
        if (this.selectedNodeIndex != resolved) {
            this.selectedNodeIndex = resolved;
            invalidate();
        }
    }

    public int getSelectedNodeIndex() {
        return selectedNodeIndex;
    }

    public void setOnNodeSelectedListener(@Nullable OnNodeSelectedListener listener) {
        this.onNodeSelectedListener = listener;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw || h != oldh) {
            cachedViewport = null;
            cachedViewportWidth = 0;
            cachedViewportHeight = 0;
            if (w <= 0 || h <= 0) {
                backdropGeneration++;
                mapBackdrop = null;
                mapAttribution = null;
            } else {
                requestMapBackdropIfNeeded();
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (topologyModel != null
                && topologyModel.isGeographic
                && getWidth() > 0
                && getHeight() > 0
                && (mapBackdrop == null || mapBackdrop.isRecycled())) {
            requestMapBackdropIfNeeded();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        backdropGeneration++;
        mapBackdrop = null;
        mapAttribution = null;
        lastRequestedModel = null;
        lastRequestedWidth = 0;
        lastRequestedHeight = 0;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        Bitmap activeBackdrop = (mapBackdrop != null && !mapBackdrop.isRecycled()) ? mapBackdrop : null;
        RouteTopologyHelper.drawTopologyOnCanvas(
                canvas,
                width,
                height,
                topologyModel,
                palette,
                selectedNodeIndex,
                density,
                activeBackdrop,
                activeBackdrop != null ? mapAttribution : null
        );
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event == null
                || !isEnabled()
                || topologyModel == null
                || topologyModel.isEmpty()
                || getWidth() <= 0
                || getHeight() <= 0) {
            return super.onTouchEvent(event);
        }

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            RouteTopologyHelper.PositionedNode nearest = findNearestNodeWithinHitRadius(
                    event.getX(),
                    event.getY()
            );
            if (nearest != null) {
                selectedNodeIndex = nearest.index;
                UiMotionHelper.tick(this);
                invalidate();
                performClick();
                if (onNodeSelectedListener != null) {
                    onNodeSelectedListener.onNodeSelected(nearest.index, nearest.stop);
                }
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void requestMapBackdropIfNeeded() {
        int width = getWidth();
        int height = getHeight();
        RouteTopologyHelper.TopologyModel model = topologyModel;
        if (model == null || model.isEmpty() || !model.isGeographic || width <= 0 || height <= 0) {
            backdropGeneration++;
            mapBackdrop = null;
            mapAttribution = null;
            lastRequestedModel = null;
            lastRequestedWidth = 0;
            lastRequestedHeight = 0;
            return;
        }

        boolean dark = palette.isDark;
        if (model == lastRequestedModel
                && width == lastRequestedWidth
                && height == lastRequestedHeight
                && dark == lastRequestedDark
                && mapBackdrop != null
                && !mapBackdrop.isRecycled()) {
            return;
        }

        RouteTopologyHelper.MapViewport viewport = getOrComputeViewport(model, width, height);
        if (viewport == null) {
            backdropGeneration++;
            mapBackdrop = null;
            mapAttribution = null;
            return;
        }

        final int requestGen = ++backdropGeneration;
        lastRequestedModel = model;
        lastRequestedWidth = width;
        lastRequestedHeight = height;
        lastRequestedDark = dark;

        RouteMapTileLoader.loadBackdropBitmapAsync(
                getContext(),
                viewport,
                width,
                height,
                dark,
                result -> {
                    if (requestGen != backdropGeneration) {
                        return;
                    }
                    if (!isAttachedToWindow()) {
                        return;
                    }
                    if (result != null && result.bitmap != null && !result.bitmap.isRecycled()) {
                        mapBackdrop = result.bitmap;
                        mapAttribution = result.attribution;
                    } else {
                        mapBackdrop = null;
                        mapAttribution = null;
                    }
                    invalidate();
                }
        );
    }

    @Nullable
    private RouteTopologyHelper.MapViewport getOrComputeViewport(
            @NonNull RouteTopologyHelper.TopologyModel model,
            int viewWidth,
            int viewHeight
    ) {
        if (!model.isGeographic || viewWidth <= 0 || viewHeight <= 0) {
            return null;
        }
        if (cachedViewport != null
                && cachedViewportWidth == viewWidth
                && cachedViewportHeight == viewHeight
                && cachedViewport.nodeScreenX.length == model.nodes.size()) {
            return cachedViewport;
        }
        cachedViewport = RouteTopologyHelper.computeWebMercatorViewport(model, viewWidth, viewHeight);
        cachedViewportWidth = viewWidth;
        cachedViewportHeight = viewHeight;
        return cachedViewport;
    }

    @Nullable
    private RouteTopologyHelper.PositionedNode findNearestNodeWithinHitRadius(float touchX, float touchY) {
        if (topologyModel == null || topologyModel.isEmpty()) {
            return null;
        }
        int viewWidth = getWidth();
        int viewHeight = getHeight();
        if (viewWidth <= 0 || viewHeight <= 0) {
            return null;
        }
        float maxRadiusPx = NODE_HIT_RADIUS_DP * getResources().getDisplayMetrics().density;
        float maxDistSq = maxRadiusPx * maxRadiusPx;

        RouteTopologyHelper.MapViewport viewport = topologyModel.isGeographic
                ? getOrComputeViewport(topologyModel, viewWidth, viewHeight)
                : null;

        RouteTopologyHelper.PositionedNode bestNode = null;
        float bestDistSq = Float.MAX_VALUE;
        List<RouteTopologyHelper.PositionedNode> nodes = topologyModel.nodes;
        for (int i = 0; i < nodes.size(); i++) {
            RouteTopologyHelper.PositionedNode node = nodes.get(i);
            float nodeX;
            float nodeY;
            if (viewport != null && i < viewport.nodeScreenX.length && i < viewport.nodeScreenY.length) {
                nodeX = viewport.nodeScreenX[i];
                nodeY = viewport.nodeScreenY[i];
            } else {
                nodeX = node.normX * viewWidth;
                nodeY = node.normY * viewHeight;
            }
            float dx = touchX - nodeX;
            float dy = touchY - nodeY;
            float distSq = dx * dx + dy * dy;
            if (distSq <= maxDistSq && distSq < bestDistSq) {
                bestDistSq = distSq;
                bestNode = node;
            }
        }
        return bestNode;
    }
}
