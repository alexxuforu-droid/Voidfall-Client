package com.voidclient.ui.render;

public class Animation {
    
    private float startValue;
    private float endValue;
    private float currentValue;
    private int duration; // ticks
    private int currentTick;
    private EasingType easing;
    private boolean complete;
    private boolean reversed;
    
    public enum EasingType {
        LINEAR,
        EASE_IN,
        EASE_OUT,
        EASE_IN_OUT,
        BOUNCE,
        ELASTIC
    }
    
    public Animation(float start, float end, int duration, EasingType easing) {
        this.startValue = start;
        this.endValue = end;
        this.currentValue = start;
        this.duration = duration;
        this.currentTick = 0;
        this.easing = easing;
        this.complete = false;
        this.reversed = false;
    }
    
    public Animation(float start, float end, int duration) {
        this(start, end, duration, EasingType.EASE_OUT);
    }
    
    public void tick() {
        if (complete) return;
        
        currentTick++;
        
        float progress = (float) currentTick / duration;
        progress = Math.min(progress, 1.0f);
        
        // Apply easing
        float easedProgress = applyEasing(progress);
        
        // Calculate current value
        currentValue = startValue + (endValue - startValue) * easedProgress;
        
        if (currentTick >= duration) {
            complete = true;
            currentValue = endValue;
        }
    }
    
    public void reverse() {
        float temp = startValue;
        startValue = endValue;
        endValue = temp;
        currentTick = 0;
        complete = false;
        reversed = !reversed;
    }
    
    public void reset(float start, float end) {
        this.startValue = start;
        this.endValue = end;
        this.currentValue = start;
        this.currentTick = 0;
        this.complete = false;
    }
    
    public void reset() {
        currentTick = 0;
        complete = false;
        currentValue = startValue;
    }
    
    private float applyEasing(float t) {
        switch (easing) {
            case LINEAR:
                return t;
            case EASE_IN:
                return t * t;
            case EASE_OUT:
                return t * (2 - t);
            case EASE_IN_OUT:
                return t < 0.5f ? 2 * t * t : -1 + (4 - 2 * t) * t;
            case BOUNCE:
                return bounceEase(t);
            case ELASTIC:
                return elasticEase(t);
            default:
                return t;
        }
    }
    
    private float bounceEase(float t) {
        if (t < 1 / 2.75f) {
            return 7.5625f * t * t;
        } else if (t < 2 / 2.75f) {
            t -= 1.5f / 2.75f;
            return 7.5625f * t * t + 0.75f;
        } else if (t < 2.5 / 2.75f) {
            t -= 2.25f / 2.75f;
            return 7.5625f * t * t + 0.9375f;
        } else {
            t -= 2.625f / 2.75f;
            return 7.5625f * t * t + 0.984375f;
        }
    }
    
    private float elasticEase(float t) {
        if (t == 0 || t == 1) return t;
        return (float) (Math.pow(2, -10 * t) * Math.sin((t - 0.1f) * 5 * Math.PI) + 1);
    }
    
    // Getters
    public float getValue() {
        return currentValue;
    }
    
    public float getProgress() {
        return (float) currentTick / duration;
    }
    
    public boolean isComplete() {
        return complete;
    }
    
    public boolean isReversed() {
        return reversed;
    }
    
    // Static factory methods
    public static Animation fadeIn(int duration) {
        return new Animation(0, 1, duration, EasingType.EASE_OUT);
    }
    
    public static Animation fadeOut(int duration) {
        return new Animation(1, 0, duration, EasingType.EASE_IN);
    }
    
    public static Animation slideIn(int duration) {
        return new Animation(-100, 0, duration, EasingType.EASE_OUT);
    }
    
    public static Animation slideOut(int duration) {
        return new Animation(0, -100, duration, EasingType.EASE_IN);
    }
    
    public static Animation scaleIn(int duration) {
        return new Animation(0.8f, 1.0f, duration, EasingType.EASE_OUT);
    }
    
    public static Animation bounceIn(int duration) {
        return new Animation(0, 1, duration, EasingType.BOUNCE);
    }
    
    public static Animation elasticIn(int duration) {
        return new Animation(0, 1, duration, EasingType.ELASTIC);
    }
}
