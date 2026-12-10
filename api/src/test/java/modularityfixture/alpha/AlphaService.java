package modularityfixture.alpha;

import modularityfixture.beta.internal.BetaSecret;

/** 다른 모듈(beta)의 internal 패키지를 일부러 쓰는 위반 견본. */
public class AlphaService {

  public String leak() {
    return new BetaSecret().value();
  }
}
