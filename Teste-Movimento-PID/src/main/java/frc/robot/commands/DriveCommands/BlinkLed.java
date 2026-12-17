/*----------------------------------------------------------------------------*/
/* Copyright (c) 2019 FIRST. All Rights Reserved.                             */
/* Open Source Software - may be modified and shared by FRC teams. The code   */
/* must be accompanied by the FIRST BSD license file in the root directory of */
/* the project.                                                               */
/*----------------------------------------------------------------------------*/

package frc.robot.commands.DriveCommands;

import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj2.command.CommandBase;
import frc.robot.subsystems.OmnidriveSubsystem;

/** Mantem o robo parado e pisca o LED Reset durante a pausa. */
public class BlinkLed extends CommandBase {
    private static final double DURATION = 5.0;
    private static final double TOGGLE_PERIOD = 0.50;
    private final OmnidriveSubsystem drive;
    private final Timer timer = new Timer();

    public BlinkLed(OmnidriveSubsystem drive) {
        this.drive = drive;
        addRequirements(drive);
    }

    @Override public void initialize() {
        drive.stop();
        timer.stop();
        timer.reset();
        timer.start();
        drive.setLedStopped(true);
    }

    @Override public void execute() {
        drive.stop();
        double elapsed = timer.get();
        boolean ledOn = elapsed < DURATION
                && ((int) (elapsed / TOGGLE_PERIOD) % 2 == 0);
        drive.setLedStopped(ledOn);
    }

    @Override public boolean isFinished() {
        return timer.get() >= DURATION;
    }

    @Override public void end(boolean interrupted) {
        timer.stop();
        drive.stop();
        drive.setLedStopped(false);
    }
}
