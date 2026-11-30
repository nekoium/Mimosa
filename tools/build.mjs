import { spawn } from 'node:child_process';
import { resolve } from 'node:path';
const java = resolve('.local/jdk-17.0.2/bin/java.exe');
const child = spawn(java, ['-classpath', '.local/gradle-8.13/lib/gradle-launcher-8.13.jar', 'org.gradle.launcher.GradleMain', '--no-daemon', '--gradle-user-home', '.local/gradle-home', ...process.argv.slice(2)], {
  stdio: 'inherit',
  windowsHide: true,
  env: { ...process.env, JAVA_HOME: resolve('.local/jdk-17.0.2'), ANDROID_USER_HOME: resolve('.local/android-home') }
});
child.on('exit', code => process.exit(code ?? 1));
