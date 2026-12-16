package edu.stusystem.common.event;

import java.util.List;

public record GradeChanged(List<StudentTerm> studentTerms, List<ClassTerm> classTerms) { }
