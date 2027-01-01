package com.zenigraph;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** アプリの起動。このパッケージの下にあるクラスを、Springが自動で見つけて使えるようにする。 */
@SpringBootApplication
public class ZenigraphApplication {

    /** サーバーを起動し、ブラウザからの要求を待つ。 */
    public static void main(String[] args) {
        SpringApplication.run(ZenigraphApplication.class, args);
    }
}
