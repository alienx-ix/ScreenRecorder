#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
o=$(mktemp -d)
trap 'rm -rf "$o"' EXIT
d=app/src/main/java/com/hakunaalabs/screenrecorder/prototype
cat >"$o/StatusTest.java" <<'JAVA'
package com.hakunaalabs.screenrecorder.prototype;
class StatusTest {
 static int checks;
 static void verify(boolean b){if(!b)throw new AssertionError(checks); checks++;}
 public static void main(String[] args){
  DeviceStatus s=new DeviceStatus();
  verify(s.battery().equals("Unavailable"));
  verify(s.heat().equals("Unavailable"));
  verify(s.warning().isEmpty());
  verify(DeviceStatus.size(-1).equals("Unavailable"));
  s.temp=430;
  verify(s.load()==0&&s.warning().isEmpty());
  s.thermal=1;verify(s.load()==0&&s.warning().isEmpty());
  s.low=true;verify(s.load()==3&&s.warning().contains("memory"));
  s.saver=true;verify(s.warning().contains("saver"));
  s.thermal=3;verify(s.load()==2&&s.warning().contains("heat"));
  s.free=95L*1024*1024;verify(s.storage()&&s.warning().contains("storage"));
  s.free=127L*1024*1024;verify(s.storage());s.free=128L*1024*1024;verify(!s.storage());
  s.low=false;s.saver=false;s.thermal=0;verify(s.load()==0&&s.warning().isEmpty());
  System.out.println("PASS "+checks+" device status, missing data, temperature and warning checks");
 }
}
JAVA
cp="$ANDROID_HOME/platforms/android-36/android.jar"
javac -cp "$cp" -d "$o" "$o"/StatusTest.java "$d"/{DeviceStatus,Policy}.java
java -cp "$o:$cp" com.hakunaalabs.screenrecorder.prototype.StatusTest
