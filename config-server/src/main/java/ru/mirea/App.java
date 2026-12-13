package ru.mirea;
import java.nio.file.*;
import org.eclipse.jgit.api.Git;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@org.springframework.cloud.config.server.EnableConfigServer
@SpringBootApplication public class App {
 public static void main(String[] args) throws Exception {
  if(System.getenv("CONFIG_GIT_URI")==null){
   Path seed=Path.of(System.getenv().getOrDefault("CONFIG_SEED","config-repo"));
   Path repo=Files.createTempDirectory("pr8-config-git-");
   try(var files=Files.list(seed)){for(Path p:files.filter(Files::isRegularFile).toList())Files.copy(p,repo.resolve(p.getFileName()));}
   try(var git=Git.init().setDirectory(repo.toFile()).setInitialBranch("main").call()){
    git.add().addFilepattern(".").call();git.commit().setAuthor("MIREA Practice","practice@localhost").setMessage("Versioned delivery platform configuration").call();
   }
   System.setProperty("spring.cloud.config.server.git.uri",repo.toUri().toString());
  }
  SpringApplication.run(App.class,args);
 }
}
