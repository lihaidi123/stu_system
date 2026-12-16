package edu.stusystem.aop;

import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import edu.stusystem.common.event.GradeChanged;
import edu.stusystem.common.event.StudentCensusChanged;
import edu.stusystem.service.common.grade.DerivedDataService;

@Aspect
@Component
public class GradeDerivationAspect {
    private final DerivedDataService derivedData;
    public GradeDerivationAspect(DerivedDataService derivedData) { this.derivedData = derivedData; }
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void derive(GradeChanged event) { derivedData.derive(event); }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void synchronizeCensus(StudentCensusChanged event) { derivedData.synchronizeCensus(event); }
}
