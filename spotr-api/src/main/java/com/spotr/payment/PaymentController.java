package com.spotr.payment;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.spotr.auth.JwtService;
import com.spotr.member.MemberDtos.MemberDetail;
import com.spotr.payment.PaymentDtos.DuePage;
import com.spotr.payment.PaymentDtos.FeeSummary;
import com.spotr.payment.PaymentDtos.PaymentRequest;
import com.spotr.payment.PaymentDtos.PaymentRow;
import com.spotr.payment.PaymentDtos.VoidRequest;

import jakarta.validation.Valid;

/** Payments and the fees screen (PRD-003 §8). Owner only; the gym always comes from the token. */
@RestController
@RequestMapping("/api/app")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/members/{memberId}/memberships/{membershipId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    MemberDetail record(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID memberId, @PathVariable UUID membershipId,
                        @Valid @RequestBody PaymentRequest req) {
        return paymentService.record(gym(jwt), JwtService.staffId(jwt), memberId, membershipId, req);
    }

    @PostMapping("/payments/{paymentId}/void")
    MemberDetail voidPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID paymentId, @Valid @RequestBody VoidRequest req) {
        return paymentService.voidPayment(gym(jwt), JwtService.staffId(jwt), paymentId, req.reason());
    }

    @GetMapping("/fees/dues")
    DuePage dues(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        return paymentService.dues(gym(jwt), page);
    }

    @GetMapping("/fees/summary")
    FeeSummary summary(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String month) {
        return paymentService.summary(gym(jwt), month);
    }

    @GetMapping("/fees/payments")
    List<PaymentRow> payments(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String month) {
        return paymentService.monthPayments(gym(jwt), month);
    }

    private static UUID gym(Jwt jwt) {
        JwtService.requireOwner(jwt);
        return JwtService.requireGymId(jwt);
    }
}
