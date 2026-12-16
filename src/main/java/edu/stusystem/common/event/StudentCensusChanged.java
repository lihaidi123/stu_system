package edu.stusystem.common.event;

import java.util.List;

public record StudentCensusChanged(List<Long> classIds) { }
