package org.gradle.wrapper;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Minimal, open-source-style Gradle distribution bootstrap for this student project.
 *  It uses only the distributionUrl from gradle-wrapper.properties, then executes Gradle.
 *  Source included separately for auditing; not the official Gradle wrapper binary. */
public final class GradleWrapperMain {
    public static void main(String[] args) throws Exception {
        Path project = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        Path propsPath = project.resolve("gradle/wrapper/gradle-wrapper.properties");
        if(!Files.isRegularFile(propsPath)) throw new IllegalStateException("Gradle wrapper properties not found: " + propsPath);
        Properties props = new Properties();
        try(InputStream in=Files.newInputStream(propsPath)) { props.load(in); }
        String url = props.getProperty("distributionUrl","");
        if(!url.startsWith("https://services.gradle.org/distributions/gradle-") || !url.endsWith("-bin.zip"))
            throw new IllegalStateException("Unexpected distributionUrl: " + url);
        String zipName=url.substring(url.lastIndexOf('/')+1);
        String version=zipName.substring("gradle-".length(),zipName.length()-"-bin.zip".length());
        String userHome=System.getenv("GRADLE_USER_HOME");
        Path home=(userHome!=null && !userHome.isBlank())?Paths.get(userHome):Paths.get(System.getProperty("user.home"),".gradle");
        Path dest=home.resolve("medicare-wrapper").resolve("gradle-"+version);
        Path program=dest.resolve("gradle-"+version).resolve("bin").resolve(isWindows()?"gradle.bat":"gradle");
        if(!Files.isRegularFile(program)) {
            Files.createDirectories(dest);
            Path downloaded=dest.resolve(zipName);
            if(!Files.exists(downloaded)) {
                System.out.println("Downloading official Gradle " + version + " from " + url);
                Path temp=dest.resolve(zipName+".part");
                try(InputStream in=new URL(url).openStream()) { Files.copy(in,temp,StandardCopyOption.REPLACE_EXISTING); }
                Files.move(temp,downloaded,StandardCopyOption.REPLACE_EXISTING);
            }
            System.out.println("Extracting Gradle " + version + "...");
            try(ZipInputStream zip=new ZipInputStream(Files.newInputStream(downloaded))) {
                ZipEntry e;
                while((e=zip.getNextEntry())!=null) {
                    Path out=dest.resolve(e.getName()).normalize();
                    if(!out.startsWith(dest)) throw new SecurityException("Unsafe ZIP entry");
                    if(e.isDirectory()) Files.createDirectories(out);
                    else {
                        Files.createDirectories(out.getParent());
                        try(OutputStream os=Files.newOutputStream(out)) { zip.transferTo(os); }
                    }
                    zip.closeEntry();
                }
            }
            if(!isWindows()) program.toFile().setExecutable(true);
            if(!Files.isRegularFile(program)) throw new IllegalStateException("Gradle distribution could not be extracted");
        }
        List<String> command=new ArrayList<>();
        if(isWindows()) { command.add("cmd.exe");command.add("/c");command.add(program.toString()); }
        else command.add(program.toString());
        command.addAll(Arrays.asList(args));
        ProcessBuilder pb=new ProcessBuilder(command).directory(project.toFile()).inheritIO();
        int exit=pb.start().waitFor();
        System.exit(exit);
    }
    private static boolean isWindows() { return System.getProperty("os.name","").toLowerCase().contains("win"); }
}
