package com.imbatok.mod;
/** Only the native double-tap heart host is routed here. */
public final class Heart {
    private Heart(){}
    private static final java.util.Map<android.view.View,Integer> views=new java.util.WeakHashMap<android.view.View,Integer>();
    private static void tint(android.view.View view) {
        int colour=LikeColors.colour();
        synchronized(views){Integer known=views.get(view);if(known!=null&&known.intValue()==colour)return;views.put(view,colour);}
        // A view-level filter also covers bitmap frames whose drawable filter is reset by the host.
        if(view instanceof android.widget.ImageView)((android.widget.ImageView)view).setColorFilter(colour,android.graphics.PorterDuff.Mode.SRC_IN);
    }
    static void refresh() {
        java.util.List<android.view.View> all;
        synchronized(views){all=new java.util.ArrayList<android.view.View>(views.keySet());}
        for(android.view.View view:all)if(view!=null && view.isAttachedToWindow())view.post(()->{
            if(view instanceof com.bytedance.tux.icon.TuxIconView)((com.bytedance.tux.icon.TuxIconView)view).setTintColor(LikeColors.colour());
            tint(view);
        });
    }
    public static void setIconRes(com.bytedance.tux.icon.TuxIconView view,int resource) {
        if(view==null)return;
        view.setTag(0x54544C48,Boolean.TRUE);
        if(applyCustomDoubleTap(view))return;
        view.setIconRes(resource);
        view.setTintColor(LikeColors.colour());
        tint(view);
    }

    // ------------------------------------------------------------ into the like button

    private static final int FLOWN=0x54544C49;
    private static final java.util.Set<Flight> ACTIVE=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<Flight,Boolean>());

    /** Reset and hide every double-tap heart animation & overlay when changing ViewPager pages. */
    public static void onPageSelected(){
        java.util.List<Flight> list;
        synchronized(ACTIVE){list=new java.util.ArrayList<Flight>(ACTIVE);}
        for(Flight f:list)if(f!=null)f.finishNow();
    }

    /**
     * A heart from a double tap does not just fade where it was: once TikTok
     * has popped it up, it flies on a curve into the like button of the video
     * on screen, shrinking to the button's size, and the button gives a little
     * bounce as it lands.
     */
    /** The like button of the video the heart is over: the rail's own, or one said to be a like. */
    private static android.view.View likeButton(android.view.View heart){
        android.view.View known=FeedRail.likeOnScreen();
        if(known!=null)return known;
        android.view.View cell=heart;
        while(cell.getParent() instanceof android.view.View){
            cell=(android.view.View)cell.getParent();
            if(cell.getClass().getName().contains("VideoViewCellRootView"))break;
        }
        return saidLike(cell,0);
    }

    private static android.view.View saidLike(android.view.View view,int depth){
        if(view==null||depth>30||!view.isShown())return null;
        CharSequence said=view.getContentDescription();
        if(said!=null){
            String words=said.toString().toLowerCase(java.util.Locale.ROOT);
            if((words.contains("лайк")||words.contains("нрав")||words.contains("like")||words.contains("вподоб"))
                    && !words.contains("комментар")&&!words.contains("comment"))return view;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.view.View found=saidLike(group.getChildAt(i),depth+1);
                if(found!=null)return found;
            }
        }
        return null;
    }

    /** Called on every native use, including hearts reused without a new drawable. */
    public static void shown(android.widget.ImageView heart){
        if(heart==null)return;
        try{
            applyCustomDoubleTap(heart);
            Object previous=heart.getTag(FLOWN);
            if(previous instanceof Flight)((Flight)previous).dispose();
            Flight next=new Flight(heart);
            heart.setTag(FLOWN,next);
            heart.addOnAttachStateChangeListener(next);
            heart.postDelayed(()->{
                if(heart.getTag(FLOWN)!=next)return;
                try{next.start();}catch(Throwable error){next.dispose();Diary.note("heart flight: "+error);}
            },260);
        }catch(Throwable error){Diary.note("heart cycle: "+error);}
    }

    private static final class Flight implements android.view.View.OnAttachStateChangeListener {
        final android.view.View heart;
        android.view.View root;
        android.graphics.drawable.Drawable copy;
        android.graphics.Bitmap picture;
        android.animation.ValueAnimator animator;
        boolean disposed,hidden,hidAtEnd;
        int visibility;
        float origAlpha=1f,origScaleX=1f,origScaleY=1f;
        Flight(android.view.View heart){
            this.heart=heart;
            origAlpha=heart.getAlpha();
            origScaleX=heart.getScaleX();
            origScaleY=heart.getScaleY();
            synchronized(ACTIVE){ACTIVE.add(this);}
        }
        @Override public void onViewAttachedToWindow(android.view.View view){}
        @Override public void onViewDetachedFromWindow(android.view.View view){dispose();}

        void removeCopy(){
            if(root!=null&&copy!=null)root.getOverlay().remove(copy);
            copy=null;picture=null;root=null;
        }
        void hideHeartView(){
            hidAtEnd=true;
            hidden=true;
            heart.clearAnimation();
            heart.setAlpha(0f);
            heart.setScaleX(0f);
            heart.setScaleY(0f);
            heart.setVisibility(android.view.View.GONE);
        }
        void finishNow(){
            if(animator!=null)animator.cancel();
            animator=null;
            removeCopy();
            hideHeartView();
        }
        void dispose(){
            if(disposed)return;
            disposed=true;
            synchronized(ACTIVE){ACTIVE.remove(this);}
            if(animator!=null)animator.cancel();
            animator=null;
            removeCopy();
            heart.removeOnAttachStateChangeListener(this);
            if(hidden){
                if(heart.getVisibility()==android.view.View.INVISIBLE||(hidAtEnd&&heart.getVisibility()==android.view.View.GONE)){
                    heart.setVisibility(visibility);
                }
                if(hidAtEnd){
                    heart.setAlpha(origAlpha);
                    heart.setScaleX(origScaleX);
                    heart.setScaleY(origScaleY);
                }
            }
            if(heart.getTag(FLOWN)==this)heart.setTag(FLOWN,null);
        }
        void start(){
        if(disposed||!heart.isAttachedToWindow()||!heart.isShown()){
            if(!disposed){hideHeartView();}
            dispose();return;
        }
        final android.view.View like=likeButton(heart);
        if(like==null||!like.isAttachedToWindow()||!like.isShown()){dispose();return;}
        if(heart.getWidth()<=0||heart.getHeight()<=0){dispose();return;}
        final float fromW=heart.getWidth()*heart.getScaleX(),fromH=heart.getHeight()*heart.getScaleY();
        if(fromW<=0||fromH<=0){hideHeartView();dispose();return;}
        // Render selected custom like glyph when custom like icon is active, otherwise snapshot TikTok's heart.
        picture=android.graphics.Bitmap.createBitmap(heart.getWidth(),heart.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas drawCanvas=new android.graphics.Canvas(picture);
        if(!drawCustomLikeGlyph(drawCanvas,heart.getWidth(),heart.getHeight())){
            heart.draw(drawCanvas);
        }
        root=heart.getRootView();
        int[] at=new int[2],rootAt=new int[2],to=new int[2];
        root.getLocationInWindow(rootAt);
        heart.getLocationInWindow(at);
        like.getLocationInWindow(to);
        // the heart's centre, where its scale left it, and the like button's
        final float x0=at[0]-rootAt[0]+heart.getWidth()*heart.getScaleX()/2f,y0=at[1]-rootAt[1]+heart.getHeight()*heart.getScaleY()/2f;
        final float x1=to[0]-rootAt[0]+like.getWidth()/2f,y1=to[1]-rootAt[1]+like.getHeight()*.38f;
        final float toSize=Math.min(like.getWidth(),like.getHeight())*.62f;
        // the curve bows out to the left and up before it comes down to the button
        final float cx=(x0+x1)/2f-Math.abs(x1-x0)*.25f,cy=Math.min(y0,y1)-root.getHeight()*.12f;
        copy=new android.graphics.drawable.BitmapDrawable(heart.getResources(),picture);
        copy.setAlpha(Math.round(255*Math.max(.3f,heart.getAlpha())));
        visibility=heart.getVisibility();hidden=true;
        heart.setVisibility(android.view.View.INVISIBLE);
        root.getOverlay().add(copy);
        android.animation.ValueAnimator flight=android.animation.ValueAnimator.ofFloat(0f,1f);
        animator=flight;
        flight.setDuration(520);
        flight.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        flight.addUpdateListener(a->{
            if(disposed||copy==null)return;
            float t=(Float)a.getAnimatedValue(),u=1-t;
            float x=u*u*x0+2*u*t*cx+t*t*x1,y=u*u*y0+2*u*t*cy+t*t*y1;
            float w=fromW+(toSize-fromW)*t,h=fromH+(toSize-fromH)*t;
            copy.setBounds(Math.round(x-w/2),Math.round(y-h/2),Math.round(x+w/2),Math.round(y+h/2));
            copy.setAlpha(Math.round(255*(1-.35f*t*t)));
        });
        flight.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){
                removeCopy();animator=null;
                hideHeartView();
                if(disposed||!like.isAttachedToWindow()||!like.isShown())return;
                like.animate().cancel();
                like.animate().scaleX(1.22f).scaleY(1.22f).setDuration(110).withEndAction(()->
                        like.animate().scaleX(1f).scaleY(1f).setDuration(240)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start()).start();
            }
        });
        flight.start();
        }
    }

    private static volatile boolean railProbed;
    private static java.lang.reflect.Method railLikeIcon;
    private static java.lang.reflect.Method railDrawLikeGlyph;
    private static java.lang.reflect.Constructor<?> paintCtor;
    private static java.lang.reflect.Constructor<?> paintDefaultCtor;

    private static void probeRail(){
        if(railProbed)return;
        railProbed=true;
        try{
            Class<?> rail=Class.forName("com.imbatok.mod.RailStyle");
            Class<?> paintCls=Class.forName("android.graphics.Paint");
            railLikeIcon=rail.getDeclaredMethod("likeIcon");
            railLikeIcon.setAccessible(true);
            railDrawLikeGlyph=rail.getDeclaredMethod("drawLikeGlyph",
                    android.graphics.Canvas.class,String.class,float.class,float.class,
                    float.class,boolean.class,int.class,paintCls);
            railDrawLikeGlyph.setAccessible(true);
            try{paintCtor=paintCls.getConstructor(int.class);}catch(Throwable ignored){}
            if(paintCtor==null){try{paintDefaultCtor=paintCls.getConstructor();}catch(Throwable ignored){}}
        }catch(Throwable ignored){}
    }

    private static String activeCustomLikeStyle(){
        probeRail();
        if(railLikeIcon==null||railDrawLikeGlyph==null)return null;
        try{
            Object styleObj=railLikeIcon.invoke(null);
            if(!(styleObj instanceof String))return null;
            String likeStyle=(String)styleObj;
            return "tiktok".equals(likeStyle)?null:likeStyle;
        }catch(Throwable ignored){
            return null;
        }
    }

    private static boolean drawCustomLikeGlyph(android.graphics.Canvas canvas,int width,int height){
        String likeStyle=activeCustomLikeStyle();
        if(likeStyle==null)return false;
        try{
            Object gp=paintCtor!=null?paintCtor.newInstance(1):paintDefaultCtor.newInstance();
            float r=Math.min(width,height)*0.42f;
            railDrawLikeGlyph.invoke(null,canvas,likeStyle,width/2f,height/2f,r,true,LikeColors.colour(),gp);
            return true;
        }catch(Throwable ignored){
            return false;
        }
    }

    private static final int CUSTOM_LIKE_TAG=0x54544C4A;
    private static volatile boolean clearFilterProbed;
    private static java.lang.reflect.Method clearFilterMethod;

    private static void clearFilter(android.view.View view){
        if(!clearFilterProbed){
            clearFilterProbed=true;
            try{clearFilterMethod=android.widget.ImageView.class.getMethod("clearColorFilter");}catch(Throwable ignored){}
        }
        if(clearFilterMethod!=null){
            try{clearFilterMethod.invoke(view);}catch(Throwable ignored){}
        }
    }

    private static boolean applyCustomDoubleTap(android.view.View view){
        if(view==null||!(((Object)view) instanceof android.widget.ImageView))return false;
        String style=activeCustomLikeStyle();
        if(style==null){
            if(view.getTag(CUSTOM_LIKE_TAG)!=null)view.setTag(CUSTOM_LIKE_TAG,null);
            return false;
        }
        int colour=LikeColors.colour();
        String key=style+"|"+colour;
        if(!key.equals(view.getTag(CUSTOM_LIKE_TAG))){
            int size=Math.max(192,Math.max(view.getWidth(),view.getHeight()));
            android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c=new android.graphics.Canvas(bmp);
            if(drawCustomLikeGlyph(c,size,size)){
                android.graphics.drawable.BitmapDrawable bd=new android.graphics.drawable.BitmapDrawable(view.getResources(),bmp);
                ((android.widget.ImageView)((Object)view)).setImageDrawable(bd);
                view.setTag(CUSTOM_LIKE_TAG,key);
            }else{
                return false;
            }
        }
        clearFilter(view);
        return true;
    }

    public static void setTintColor(com.bytedance.tux.icon.TuxIconView view,int ignored) {
        if(view==null)return;
        view.setTag(0x54544C48,Boolean.TRUE);
        if(view.getTag(CUSTOM_LIKE_TAG)!=null){
            clearFilter(view);
            return;
        }
        view.setTintColor(LikeColors.colour());
        tint(view);
    }
    public static void setImageDrawable(android.widget.ImageView view,android.graphics.drawable.Drawable image) {
        if(view==null)return;
        view.setTag(0x54544C48,Boolean.TRUE);
        if(applyCustomDoubleTap(view))return;
        view.setImageDrawable(image);
        tint(view);
    }
}
