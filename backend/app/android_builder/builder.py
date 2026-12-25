"""STAR DEVELOPER AI - Android App Builder"""

import os
import subprocess
import json
import tempfile
import shutil
from typing import Dict, List, Optional, Any
from pathlib import Path

logger = logging.getLogger(__name__)


class AndroidBuilder:
    """Builds Android applications from Python-generated code."""

    def __init__(self, android_sdk_path: str = None):
        # Set Android SDK path
        self.android_sdk = android_sdk_path or os.getenv(
            "ANDROID_SDK_ROOT", 
            "/usr/local/lib/android/sdk"
        )
        self.platform_tools = Path(self.android_sdk) / "platform-tools"
        self.build_tools = Path(self.android_sdk) / "build-tools"
        
        # Find latest build tools version
        self.build_tools_version = self._find_latest_build_tools()
        
        # Android project structure
        self.gradle_wrapper_present = False

    def _find_latest_build_tools(self) -> str:
        """Find the latest available build tools version."""
        if not self.build_tools.exists():
            return "33.0.0"  # Default
        
        versions = []
        for item in self.build_tools.iterdir():
            if item.is_dir():
                try:
                    version = float(item.name.split(".")[0])
                    versions.append(version)
                except ValueError:
                    pass
        
        if versions:
            return str(max(versions)) + ".0.0"
        return "33.0.0"

    def create_android_project(
        self,
        project_name: str,
        package_name: str,
        activity_name: str = "MainActivity",
        min_sdk: int = 21,
        target_sdk: int = 33,
    ) -> Optional[str]:
        """Create a new Android Studio project."""
        try:
            project_dir = Path.cwd() / project_name
            
            if project_dir.exists():
                logger.warning(f"Project {project_name} already exists")
                return None
            
            # Create project directory
            project_dir.mkdir(parents=True, exist_ok=True)
            
            # Create directory structure
            src_dir = project_dir / "app" / "src" / "main" / "java" / package_name.replace(".", "/")
            res_dir = project_dir / "app" / "src" / "main" / "res"
            assets_dir = project_dir / "app" / "src" / "main" / "assets"
            
            # Create directories
            src_dir.mkdir(parents=True, exist_ok=True)
            res_dir.mkdir(parents=True, exist_ok=True)
            assets_dir.mkdir(parents=True, exist_ok=True)
            
            # Create AndroidManifest.xml
            manifest = f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{package_name}"
    android:versionCode="1"
    android:versionName="1.0">

    <uses-sdk
        android:minSdkVersion="{min_sdk}"
        android:targetSdkVersion="{target_sdk}" />

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true">
        
        <activity
            android:name=".{activity_name}"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>'''
            
            # Create res/values/strings.xml
            strings_xml = '''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">STAR DEVELOPER AI App</string>
    <string name="hello_world">Hello world!</string>
</resources>'''
            
            # Create res/layout/activity_main.xml
            layout_xml = '''<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="16dp">
    
    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/hello_world"
        android:textSize="18sp" />
    
    <Button
        android:id="@+id/button_generate"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="Generate" />
    
    <TextView
        android:id="@+id/text_output"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:text=""
        android:layout_marginTop="16dp"
        android:textSize="16sp" />
</LinearLayout>'''
            
            # Create Java source file
            java_file = src_dir / f"{activity_name}.java"
            java_content = f'''package {package_name.replace(".", "")};

import android.os.Bundle;
import android.app.Activity;
import android.widget.Button;
import android.widget.TextView;

public class {activity_name} extends Activity {{
    /** Called when the activity is first created. */
    @Override
    public void onCreate(Bundle savedInstanceState) {{
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        // TODO: Add generated code here
    }}
}}'''
            
            # Write all files
            (project_dir / "AndroidManifest.xml").write_text(manifest, encoding="utf-8")
            
            values_dir = project_dir / "app" / "src" / "main" / "res" / "values"
            values_dir.mkdir(parents=True, exist_ok=True)
            (values_dir / "strings.xml").write_text(strings_xml, encoding="utf-8")
            
            layout_dir = project_dir / "app" / "src" / "main" / "res" / "layout"
            layout_dir.mkdir(parents=True, exist_ok=True)
            (layout_dir / "activity_main.xml").write_text(layout_xml, encoding="utf-8")
            
            (project_dir / package_name.replace(".", "/") / f"{activity_name}.java").parent.mkdir(
                parents=True, exist_ok=True
            )
            (project_dir / package_name.replace(".", "/") / f"{activity_name}.java").write_text(
                java_content, encoding="utf-8"
            )
            
            # Create build.gradle (legacy)
            build_gradle = '''apply plugin: 'com.android.application'
android {
    compileSdk 33
    buildToolsVersion "33.0.0"
    
    defaultConfig {
        applicationId "{package_name}"
        minSdk {min_sdk}
        targetSdk {target_sdk}
        versionCode 1
        versionName "1.0"
        
        multiDexEnabled true
    }
    
    buildTypes {
        release {
            minifyEnabled false
            proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
        }
    }
}
    
    dependencies {
        implementation 'androidx.appcompat:appcompat:1.6.1'
        implementation 'androidx.constraintlayout:constraintlayout:2.1.4'
    }'''
            
            (project_dir / "build.gradle").write_text(build_gradle, encoding="utf-8")
            
            # Create settings.gradle
            settings_gradle = '''include ':app''''
            (project_dir / "settings.gradle").write_text(settings_gradle, encoding="utf-8")
            
            # Create gradle wrapper
            self._create_gradle_wrapper(project_dir)
            
            logger.info(f"Created Android project: {project_name}")
            return project_name
            
        except Exception as e:
            logger.error(f"Failed to create Android project: {e}")
            return None

    def _create_gradle_wrapper(self, project_dir: Path):
        """Create Gradle wrapper for the project."""
        gradle_dir = project_dir / "gradle"
        gradle_dir.mkdir(parents=True, exist_ok=True)
        
        # Create wrapper properties
        properties = """distributionBase=GRADLEW_DIST_BASE
distributionPath=GRADLEW_DIST_PATH
zipscript=GRADLEW_ZIP_SCRIPT
artifacts=GRADLEW_ARTIFACTS
directoryPerBuild=true
showLicenses=true"""
        
        (gradle_dir / "wrapper.properties").write_text(properties, encoding="utf-8")
        
        # Create gradle wrapper JARs (simplified - in real app, download from Gradle)
        # For now, we'll just note that they need to be present
        
        # Create the gradle wrapper shell scripts
        wrapper_dir = project_dir / "gradlew"
        wrapper_dir.mkdir(parents=True, exist_ok=True)
        
        # Create gradlew
        gradlew_path = project_dir / "gradlew"
        gradlew_path.write_text("#!/bin/bash\nexport JAVA_HOME=/usr/lib/jvm/java-11-openjdk\nexport PATH=$JAVA_HOME/bin:$PATH\nexec \"$DIR/gradle/wrapper/gradle.jar\" \"$@\"", encoding="utf-8")
        os.chmod(gradlew_path, 0o755)
        
        # Create gradle wrapper properties
        (project_dir / "gradle/wrapper/gradle-wrapper.properties").write_text(
            "distributionBase=GRADLE_DIST_BASE\n"
            "distributionPath=GRADLE_DIST_PATH\n"
            "zipStoreBase=GRADLE_ZIP_STORE_BASE\n"
            "zipStorePath=GRADLE_ZIP_STORE_PATH\n"
            "distributionUrl=https://services.gradle.org/distributions/gradle-8.2-all.zip\n",
            encoding="utf-8"
        )

    def build_apk(self, project_path: str) -> Optional[Dict[str, Any]]:
        """Build an Android APK from the project."""
        try:
            project_path = Path(project_path)
            
            if not (project_path / "gradlew").exists():
                logger.error("Gradle wrapper not found, cannot build APK")
                return None
            
            # Make gradlew executable
            os.chmod(project_path / "gradlew", 0o755)
            
            # Run Gradle assembleRelease
            result = subprocess.run(
                [str(project_path / "gradlew"), "assembleRelease"],
                cwd=project_path,
                capture_output=True,
                text=True,
                timeout=300,  # 5 minute timeout
            )
            
            # Check for APK output
            app_basename = None
            for suffix in ["-release", "-release"]:
                apk_pattern = f"**/*{suffix}.apk"
                for apk_file in project_path.rglob("*.apk"):
                    app_basename = apk_file.name
                    break
            
            # Also check common locations
            if not app_basename:
                debug_apk = project_path / "app" / "build" / "outputs" / "apk" / "debug"
                release_apk = project_path / "app" / "build" / "outputs" / "apk" / "release"
                
                if release_apk.exists():
                    apk_files = list(release_apk.rglob("*.apk"))
                    if apk_files:
                        app_basename = apk_files[0].name
                elif debug_apk.exists():
                    apk_files = list(debug_apk.rglob("*.apk"))
                    if apk_files:
                        app_basename = apk_files[0].name
            
            if not app_basename:
                # Look anywhere
                apk_files = list(project_path.rglob("*.apk"))
                if apk_files:
                    app_basename = apk_files[0].name
            
            if app_basename:
                result_info = {
                    "status": "success" if result.returncode == 0 else "failed",
                    "apk_path": str(project_path / app_basename) if app_basename else None,
                    "apk_name": app_basename,
                    "output": result.stdout,
                    "errors": result.stderr,
                    "return_code": result.returncode,
                }
                
                if result.returncode == 0:
                    logger.info(f"Successfully built APK: {app_basename}")
                else:
                    logger.error(f"APK build failed: {result.stderr}")
                
                return result_info
            else:
                return {
                    "status": "failed",
                    "message": "No APK found after build",
                    "output": result.stdout,
                    "errors": result.stderr,
                    "return_code": result.returncode,
                }
            
        except subprocess.TimeoutExpired:
            logger.error("APK build timed out")
            return {
                "status": "timeout",
                "message": "APK build timed out after 5 minutes",
            }
        except Exception as e:
            logger.error(f"APK build error: {e}")
            return {
                "status": "error",
                "message": str(e),
            }
    
    def build_aab(self, project_path: str) -> Optional[Dict[str, Any]]:
        """Build an Android App Bundle (AAB) from the project."""
        try:
            project_path = Path(project_path)
            
            # Check for bundle tool
            bundle_tool = shutil.which("bundletool")
            if not bundle_tool:
                # Try to use gradle if bundle plugin is configured
                result = subprocess.run(
                    [str(project_path / "gradlew"), "bundleRelease"],
                    cwd=project_path,
                    capture_output=True,
                    text=True,
                    timeout=300,
                )
                
                # Look for AAB output
                aab_path = None
                bundle_output = project_path / "app" / "build" / "outputs" / "bundle"
                
                if bundle_output.exists():
                    aab_files = list(bundle_output.rglob("*.aab"))
                    if aab_files:
                        aab_path = aab_files[0]
                
                return {
                    "status": "success" if result.returncode == 0 else "failed",
                    "aab_path": str(aab_path) if aab_path else None,
                    "aab_name": aab_path.name if aab_path else None,
                    "output": result.stdout,
                    "errors": result.stderr,
                    "return_code": result.returncode,
                }
            
            # Use bundletool if available
            # This is a simplified implementation
            return {
                "status": "not_implemented",
                "message": "AAB building with bundletool not yet implemented",
            }
            
        except Exception as e:
            logger.error(f"AAB build error: {e}")
            return {
                "status": "error",
                "message": str(e),
            }
    
    def install_apk(self, apk_path: str, device_id: str = None) -> bool:
        """Install an APK on a connected Android device."""
        try:
            adb_cmd = ["adb", "install", "-r", apk_path]
            
            if device_id:
                adb_cmd = ["adb", "-s", device_id, "install", "-r", apk_path]
            
            result = subprocess.run(
                adb_cmd,
                capture_output=True,
                text=True,
                timeout=60,
            )
            
            success = result.returncode == 0
            
            if success:
                logger.info(f"Successfully installed APK: {apk_path}")
            else:
                logger.error(f"APK installation failed: {result.stderr}")
            
            return success
            
        except Exception as e:
            logger.error(f"APK installation error: {e}")
            return False
    
    def list_connected_devices(self) -> List[str]:
        """List connected Android devices."""
        try:
            result = subprocess.run(
                ["adb", "devices"],
                capture_output=True,
                text=True,
                timeout=30,
            )
            
            devices = []
            lines = result.stdout.strip().split("\n")
            
            for line in lines[1:]:  # Skip header
                parts = line.split("\t")
                if len(parts) >= 2 and parts[1] == "device":
                    devices.append(parts[0])
            
            return devices
            
        except Exception as e:
            logger.error(f"Failed to list devices: {e}")
            return []