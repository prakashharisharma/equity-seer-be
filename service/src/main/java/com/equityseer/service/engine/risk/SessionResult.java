package com.equityseer.service.engine.risk;

import com.equityseer.modal.engine.ExitFill;
import com.equityseer.modal.engine.PositionState;
import java.util.List;

/** Position after one trading session and the sells executed during it. */
public record SessionResult(PositionState position, List<ExitFill> fills) {

  public SessionResult {
    fills = fills == null ? List.of() : List.copyOf(fills);
  }
}
