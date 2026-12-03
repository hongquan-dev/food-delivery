package com.fooddelivery.apiflow.testapp.verifier;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * One endpoint per broken {@code <validator>} of {@code routes/verifier/broken.xml}, so each of those routes has a
 * controller and only its validator problem is reported.
 */
@RestController
public class CheckController {

    @GetMapping({"/checks/a", "/checks/b", "/checks/c", "/checks/d", "/checks/e", "/checks/f", "/checks/g",
            "/checks/h", "/checks/hidden"})
    public String check() {
        return "check";
    }
}
