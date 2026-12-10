package com.imbatok.mod;
/** Small verified model accessors; cache both hits and misses for methods and fields. */
final class NativeRead {
 private static final java.util.concurrent.ConcurrentHashMap<String,java.lang.reflect.Method> methods=new java.util.concurrent.ConcurrentHashMap<>();
 private static final java.util.Set<String> absent=java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
 private static final java.util.concurrent.ConcurrentHashMap<String,java.lang.reflect.Field> fields=new java.util.concurrent.ConcurrentHashMap<>();
 private static final java.util.Set<String> absentFields=java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
 private static volatile java.lang.reflect.Method itemMethod;
 private static volatile boolean itemLooked;

 static Object get(Object object,String name){
  if(object==null)return null;
  String key=object.getClass().getName()+"#"+name;
  try{
   if(absent.contains(key))return null;
   java.lang.reflect.Method m=methods.get(key);
   if(m==null){
    try{
     m=object.getClass().getMethod(name);
     m.setAccessible(true);
     if(methods.size()<512)methods.putIfAbsent(key,m);
    }catch(NoSuchMethodException e){
     if(absent.size()<512)absent.add(key);
     return null;
    }
   }
   return m.invoke(object);
  }catch(Throwable error){return null;}
 }

 static Object field(Object object,String name){
  if(object==null)return null;
  String key=object.getClass().getName()+"#"+name;
  try{
   if(absentFields.contains(key))return null;
   java.lang.reflect.Field f=fields.get(key);
   if(f==null){
    try{
     f=object.getClass().getField(name);
     f.setAccessible(true);
     if(fields.size()<512)fields.putIfAbsent(key,f);
    }catch(NoSuchFieldException e){
     if(absentFields.size()<512)absentFields.add(key);
     return null;
    }
   }
   return f.get(object);
  }catch(Throwable ignored){return null;}
 }

 static long number(Object object){return object instanceof Number?((Number)object).longValue():0;}
 static String string(Object object){return object instanceof String?(String)object:"";}
 static String uid(Object user){return string(get(user,"getUid"));}
 static String aid(Object post){return string(get(post,"getAid"));}

 static Object item(Object component){
  // 47.2.41: ReusedAssem.LLJJJJLIIL -> 1B0Z.LL is VideoItemParams.
  Object payload=field(field(component,"LLJJJJLIIL"),"LL");if(payload!=null)return payload;
  try{
   java.lang.reflect.Method m=itemMethod;
   if(m==null&&!itemLooked){
    itemLooked=true;
    Class<?> type=Class.forName("com.bytedance.assem.arch.reused.ReusedAssem");
    m=Class.forName("X.0cP2").getMethod("LIZ",type);
    m.setAccessible(true);
    itemMethod=m;
   }
   return m==null?null:m.invoke(null,component);
  }catch(Throwable ignored){return null;}
 }

 static void floating(Object object,String name,float value)throws Exception{
  java.lang.reflect.Method method=object.getClass().getMethod(name,float.class);method.setAccessible(true);method.invoke(object,value);
 }
}
